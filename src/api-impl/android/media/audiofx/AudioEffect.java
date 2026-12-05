package android.media.audiofx;

import java.util.UUID;

/* No audio effects are implemented: queryEffects() is empty and the
 * pre-processing effects report isAvailable() == false, like a device
 * without them (apps such as WebRTC then use their own processing). */
public class AudioEffect {
	public static final UUID EFFECT_TYPE_ENV_REVERB = UUID.fromString("c2e5d5f0-94bd-4763-9cac-4e234d06839e");
	public static final UUID EFFECT_TYPE_PRESET_REVERB = UUID.fromString("47382d60-ddd8-11db-bf3a-0002a5d5c51b");
	public static final UUID EFFECT_TYPE_EQUALIZER = UUID.fromString("0bed4300-ddd6-11db-8f34-0002a5d5c51b");
	public static final UUID EFFECT_TYPE_BASS_BOOST = UUID.fromString("0634f220-ddd4-11db-a0fc-0002a5d5c51b");
	public static final UUID EFFECT_TYPE_VIRTUALIZER = UUID.fromString("37cc2c00-dddd-11db-8577-0002a5d5c51b");
	public static final UUID EFFECT_TYPE_AGC = UUID.fromString("0a8abfe0-654c-11e0-ba26-0002a5d5c51b");
	public static final UUID EFFECT_TYPE_AEC = UUID.fromString("7b491460-8d4d-11e0-bd61-0002a5d5c51b");
	public static final UUID EFFECT_TYPE_NS = UUID.fromString("58b4b260-8e06-11e0-aa8e-0002a5d5c51b");
	public static final UUID EFFECT_TYPE_LOUDNESS_ENHANCER = UUID.fromString("fe3199be-aed0-413f-87bb-11260eb63cf1");
	public static final UUID EFFECT_TYPE_NULL = UUID.fromString("ec7178ec-e5e1-4432-a3f4-4657e6795210");

	public static final String EFFECT_INSERT = "Insert";
	public static final String EFFECT_AUXILIARY = "Auxiliary";
	public static final String EFFECT_PRE_PROCESSING = "Pre Processing";
	public static final String EFFECT_POST_PROCESSING = "Post Processing";

	public static final int SUCCESS = 0;
	public static final int ERROR = -1;
	public static final int ALREADY_EXISTS = -2;
	public static final int ERROR_NO_INIT = -3;
	public static final int ERROR_BAD_VALUE = -4;
	public static final int ERROR_INVALID_OPERATION = -5;
	public static final int ERROR_NO_MEMORY = -6;
	public static final int ERROR_DEAD_OBJECT = -7;

	public static class Descriptor {
		public UUID type;
		public UUID uuid;
		public String connectMode;
		public String name;
		public String implementor;

		public Descriptor() {}

		public Descriptor(String type, String uuid, String connectMode, String name, String implementor) {
			this.type = UUID.fromString(type);
			this.uuid = UUID.fromString(uuid);
			this.connectMode = connectMode;
			this.name = name;
			this.implementor = implementor;
		}
	}

	private boolean enabled;

	public static Descriptor[] queryEffects() {
		return new Descriptor[0];
	}

	public Descriptor getDescriptor() {
		return new Descriptor();
	}

	public int getId() {
		return 0;
	}

	public boolean hasControl() {
		return true;
	}

	public boolean getEnabled() {
		return enabled;
	}

	public int setEnabled(boolean enable) {
		enabled = enable;
		return SUCCESS;
	}

	public void release() {}
}
