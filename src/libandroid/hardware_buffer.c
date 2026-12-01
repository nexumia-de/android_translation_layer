/* NDK AHardwareBuffer (android/hardware_buffer.h, API 26). ATL has no gralloc buffers that could
 * be shared with the GPU, so allocation fails like on a device without the usage asked for; apps
 * check the result and fall back to ordinary memory. The functions exist so that libraries which
 * reference them (Instagram's libscrollmerged.so) can be linked. */

#include <errno.h>
#include <stddef.h>
#include <stdint.h>
#include <string.h>

typedef struct AHardwareBuffer AHardwareBuffer;

typedef struct AHardwareBuffer_Desc {
	uint32_t width;
	uint32_t height;
	uint32_t layers;
	uint32_t format;
	uint64_t usage;
	uint32_t stride;
	uint32_t rfu0;
	uint64_t rfu1;
} AHardwareBuffer_Desc;

struct ARect;

int AHardwareBuffer_allocate(const AHardwareBuffer_Desc *desc, AHardwareBuffer **out_buffer)
{
	if (out_buffer)
		*out_buffer = NULL;
	return -ENOSYS;
}

int AHardwareBuffer_isSupported(const AHardwareBuffer_Desc *desc)
{
	return 0;
}

/* no buffer can exist, so these only get NULL or a buffer that came from nowhere */
void AHardwareBuffer_acquire(AHardwareBuffer *buffer) {}

void AHardwareBuffer_release(AHardwareBuffer *buffer) {}

void AHardwareBuffer_describe(const AHardwareBuffer *buffer, AHardwareBuffer_Desc *out_desc)
{
	if (out_desc)
		memset(out_desc, 0, sizeof(*out_desc));
}

int AHardwareBuffer_lock(AHardwareBuffer *buffer, uint64_t usage, int32_t fence, const struct ARect *rect, void **out_virtual_address)
{
	if (out_virtual_address)
		*out_virtual_address = NULL;
	return -EINVAL;
}

int AHardwareBuffer_unlock(AHardwareBuffer *buffer, int32_t *fence)
{
	if (fence)
		*fence = -1;
	return -EINVAL;
}

/* EGL_ANDROID_get_native_client_buffer: no AHardwareBuffer can be imported, EGL returns NULL on error */
void *eglGetNativeClientBufferANDROID(const AHardwareBuffer *buffer)
{
	return NULL;
}
