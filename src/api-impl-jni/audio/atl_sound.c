#include <errno.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <stdio.h>
#include <unistd.h>

#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/channel_layout.h>
#include <libswresample/swresample.h>

#include "atl_sound.h"

#define MAX_RATE 48000
#define IO_BUFFER_SIZE 16384

/* reads [offset, offset + length) of the fd with pread, so the fd's own position stays */
struct fd_io {
	int fd;
	gint64 offset;
	gint64 length; // < 0: to the end of the file
	gint64 pos;
};

static gint64 io_size(struct fd_io *io)
{
	if (io->length >= 0)
		return io->length;
	struct stat st;
	if (fstat(io->fd, &st) < 0)
		return -1;
	return st.st_size - io->offset;
}

static int io_read(void *opaque, uint8_t *buf, int size)
{
	struct fd_io *io = opaque;
	if (io->length >= 0)
		size = MIN(size, io->length - io->pos);
	if (size <= 0)
		return AVERROR_EOF;
	ssize_t ret;
	do {
		ret = pread(io->fd, buf, size, io->offset + io->pos);
	} while (ret < 0 && errno == EINTR);
	if (ret < 0)
		return AVERROR(errno);
	if (ret == 0)
		return AVERROR_EOF;
	io->pos += ret;
	return ret;
}

static int64_t io_seek(void *opaque, int64_t offset, int whence)
{
	struct fd_io *io = opaque;
	gint64 size = io_size(io);

	switch (whence & ~AVSEEK_FORCE) {
		case AVSEEK_SIZE:
			return size >= 0 ? size : AVERROR(ENOSYS);
		case SEEK_SET:
			break;
		case SEEK_CUR:
			offset += io->pos;
			break;
		case SEEK_END:
			if (size < 0)
				return AVERROR(ENOSYS);
			offset += size;
			break;
		default:
			return AVERROR(EINVAL);
	}
	if (offset < 0)
		return AVERROR(EINVAL);
	io->pos = offset;
	return offset;
}

struct pcm_buffer {
	int16_t *data;
	gint64 frames;
	gint64 capacity; // frames
	int channels;
};

static int16_t *pcm_reserve(struct pcm_buffer *pcm, gint64 frames)
{
	if (pcm->frames + frames > pcm->capacity) {
		pcm->capacity = MAX(pcm->capacity * 2, pcm->frames + frames);
		pcm->data = g_realloc(pcm->data, pcm->capacity * pcm->channels * sizeof(int16_t));
	}
	return pcm->data + pcm->frames * pcm->channels;
}

/* converts what swr has (frame NULL: the rest) and appends it; FALSE when full */
static gboolean append_frames(struct pcm_buffer *pcm, SwrContext *swr, AVFrame *frame, gint64 max_frames)
{
	int in_samples = frame ? frame->nb_samples : 0;
	int out_samples = swr_get_out_samples(swr, in_samples);
	if (out_samples <= 0)
		return TRUE;
	uint8_t *out = (uint8_t *)pcm_reserve(pcm, out_samples);
	int converted = swr_convert(swr, &out, out_samples, frame ? (const uint8_t **)frame->extended_data : NULL, in_samples);
	if (converted > 0)
		pcm->frames += converted;
	if (max_frames > 0 && pcm->frames >= max_frames) {
		pcm->frames = max_frames;
		return FALSE;
	}
	return TRUE;
}

static ATLSound *decode(struct fd_io *io, gint64 max_bytes, gint64 max_ms)
{
	AVFormatContext *fmt = NULL;
	AVIOContext *avio = NULL;
	AVCodecContext *ctx = NULL;
	SwrContext *swr = NULL;
	AVPacket *packet = NULL;
	AVFrame *frame = NULL;
	const AVCodec *codec = NULL;
	AVChannelLayout in_layout = {0};
	struct pcm_buffer pcm = {0};
	ATLSound *sound = NULL;
	gboolean failed = TRUE;
	gboolean full = FALSE;
	int stream_index;
	int out_rate;
	gint64 max_frames = 0;
	gint64 too_long_frames = 0;

	uint8_t *io_buffer = av_malloc(IO_BUFFER_SIZE);
	avio = avio_alloc_context(io_buffer, IO_BUFFER_SIZE, 0, io, io_read, NULL, io_seek);
	fmt = avformat_alloc_context();
	if (!avio || !fmt)
		goto out;
	fmt->pb = avio;
	fmt->flags |= AVFMT_FLAG_CUSTOM_IO;
	if (avformat_open_input(&fmt, "", NULL, NULL) < 0) {
		fmt = NULL; // freed by avformat_open_input
		goto out;
	}
	if (avformat_find_stream_info(fmt, NULL) < 0)
		goto out;
	stream_index = av_find_best_stream(fmt, AVMEDIA_TYPE_AUDIO, -1, -1, &codec, 0);
	if (stream_index < 0 || !codec)
		goto out;
	if (max_ms > 0 && fmt->duration != AV_NOPTS_VALUE && fmt->duration / 1000 > max_ms)
		goto out;
	ctx = avcodec_alloc_context3(codec);
	if (!ctx || avcodec_parameters_to_context(ctx, fmt->streams[stream_index]->codecpar) < 0)
		goto out;
	ctx->pkt_timebase = fmt->streams[stream_index]->time_base;
	if (avcodec_open2(ctx, codec, NULL) < 0 || ctx->sample_rate <= 0 || ctx->ch_layout.nb_channels <= 0)
		goto out;

	if (ctx->ch_layout.order == AV_CHANNEL_ORDER_UNSPEC)
		av_channel_layout_default(&in_layout, ctx->ch_layout.nb_channels);
	else
		av_channel_layout_copy(&in_layout, &ctx->ch_layout);
	pcm.channels = ctx->ch_layout.nb_channels == 1 ? 1 : 2;
	out_rate = MIN(ctx->sample_rate, MAX_RATE);
	AVChannelLayout out_layout = pcm.channels == 1 ? (AVChannelLayout)AV_CHANNEL_LAYOUT_MONO : (AVChannelLayout)AV_CHANNEL_LAYOUT_STEREO;
	if (swr_alloc_set_opts2(&swr, &out_layout, AV_SAMPLE_FMT_S16, out_rate,
	                        &in_layout, ctx->sample_fmt, ctx->sample_rate, 0, NULL) < 0 ||
	    swr_init(swr) < 0)
		goto out;

	if (max_bytes > 0)
		max_frames = max_bytes / (pcm.channels * sizeof(int16_t));
	if (max_ms > 0)
		too_long_frames = max_ms * out_rate / 1000 + out_rate / 10; // some slack for encoder padding

	packet = av_packet_alloc();
	frame = av_frame_alloc();
	gboolean input_done = FALSE;
	while (!full) {
		int ret;
		if (!input_done) {
			ret = av_read_frame(fmt, packet);
			if (ret < 0) {
				input_done = TRUE;
				avcodec_send_packet(ctx, NULL);
			} else {
				if (packet->stream_index == stream_index)
					avcodec_send_packet(ctx, packet); // a damaged packet is skipped, as decoders do
				av_packet_unref(packet);
			}
		}
		while ((ret = avcodec_receive_frame(ctx, frame)) >= 0) {
			full = !append_frames(&pcm, swr, frame, max_frames);
			av_frame_unref(frame);
			if (full)
				break;
			if (too_long_frames > 0 && pcm.frames > too_long_frames)
				goto out;
		}
		if (ret == AVERROR_EOF || (input_done && ret == AVERROR(EAGAIN)))
			break;
	}
	if (!full)
		append_frames(&pcm, swr, NULL, max_frames);
	if (too_long_frames > 0 && pcm.frames > too_long_frames)
		goto out;
	if (pcm.frames == 0)
		goto out;

	sound = g_new0(ATLSound, 1);
	g_atomic_ref_count_init(&sound->ref);
	sound->data = g_realloc(pcm.data, pcm.frames * pcm.channels * sizeof(int16_t));
	pcm.data = NULL;
	sound->frames = pcm.frames;
	sound->channels = pcm.channels;
	sound->rate = out_rate;
	failed = FALSE;

out:
	g_free(pcm.data);
	av_frame_free(&frame);
	av_packet_free(&packet);
	swr_free(&swr);
	av_channel_layout_uninit(&in_layout);
	avcodec_free_context(&ctx);
	avformat_close_input(&fmt);
	if (avio) {
		av_freep(&avio->buffer);
		avio_context_free(&avio);
	} else {
		av_free(io_buffer);
	}
	return failed ? NULL : sound;
}

ATLSound *atl_sound_decode_fd(int fd, gint64 offset, gint64 length, gint64 max_bytes, gint64 max_ms)
{
	struct fd_io io = {.fd = fd, .offset = MAX(offset, 0), .length = length, .pos = 0};
	return decode(&io, max_bytes, max_ms);
}

ATLSound *atl_sound_decode_path(const char *path, gint64 max_bytes, gint64 max_ms)
{
	int fd = open(path, O_RDONLY | O_CLOEXEC);
	if (fd < 0)
		return NULL;
	ATLSound *sound = atl_sound_decode_fd(fd, 0, -1, max_bytes, max_ms);
	close(fd);
	return sound;
}

ATLSound *atl_sound_ref(ATLSound *sound)
{
	g_atomic_ref_count_inc(&sound->ref);
	return sound;
}

void atl_sound_unref(ATLSound *sound)
{
	if (sound && g_atomic_ref_count_dec(&sound->ref)) {
		g_free(sound->data);
		g_free(sound);
	}
}

gint64 atl_sound_duration_ms(ATLSound *sound)
{
	return sound->frames * 1000 / sound->rate;
}
