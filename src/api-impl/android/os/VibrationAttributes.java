package android.os;

import android.media.AudioAttributes;

/* API 33; ATL's Vibrator does not use them */
public final class VibrationAttributes implements Parcelable {
	public static final int USAGE_CLASS_UNKNOWN = 0x0;
	public static final int USAGE_CLASS_ALARM = 0x1;
	public static final int USAGE_CLASS_FEEDBACK = 0x2;
	public static final int USAGE_CLASS_MEDIA = 0x3;
	public static final int USAGE_CLASS_MASK = 0xF;
	public static final int USAGE_UNKNOWN = USAGE_CLASS_UNKNOWN;
	public static final int USAGE_ALARM = 0x10 | USAGE_CLASS_ALARM;
	public static final int USAGE_RINGTONE = 0x20 | USAGE_CLASS_ALARM;
	public static final int USAGE_NOTIFICATION = 0x30 | USAGE_CLASS_ALARM;
	public static final int USAGE_COMMUNICATION_REQUEST = 0x40 | USAGE_CLASS_ALARM;
	public static final int USAGE_TOUCH = 0x10 | USAGE_CLASS_FEEDBACK;
	public static final int USAGE_PHYSICAL_EMULATION = 0x20 | USAGE_CLASS_FEEDBACK;
	public static final int USAGE_HARDWARE_FEEDBACK = 0x30 | USAGE_CLASS_FEEDBACK;
	public static final int USAGE_ACCESSIBILITY = 0x40 | USAGE_CLASS_FEEDBACK;
	public static final int USAGE_IME_FEEDBACK = 0x50 | USAGE_CLASS_FEEDBACK;
	public static final int USAGE_MEDIA = 0x10 | USAGE_CLASS_MEDIA;
	public static final int FLAG_BYPASS_INTERRUPTION_POLICY = 0x1;

	private final int usage;
	private final int flags;

	private VibrationAttributes(int usage, int flags) {
		this.usage = usage;
		this.flags = flags;
	}

	public static VibrationAttributes createForUsage(int usage) {
		return new Builder().setUsage(usage).build();
	}

	public int getUsage() { return usage; }

	public int getUsageClass() { return usage & USAGE_CLASS_MASK; }

	public int getFlags() { return flags; }

	public boolean isFlagSet(int flag) { return (flags & flag) != 0; }

	public int getAudioUsage() { return AudioAttributes.USAGE_UNKNOWN; }

	@Override
	public int describeContents() { return 0; }

	@Override
	public void writeToParcel(Parcel dest, int flags) {
		dest.writeInt(usage);
		dest.writeInt(this.flags);
	}

	public static final Parcelable.Creator<VibrationAttributes> CREATOR = new Parcelable.Creator<VibrationAttributes>() {
		public VibrationAttributes createFromParcel(Parcel in) {
			return new VibrationAttributes(in.readInt(), in.readInt());
		}
		public VibrationAttributes[] newArray(int size) {
			return new VibrationAttributes[size];
		}
	};

	public static final class Builder {
		private int usage = USAGE_UNKNOWN;
		private int flags;

		public Builder() {}

		public Builder(VibrationAttributes attributes) {
			if (attributes != null) {
				usage = attributes.usage;
				flags = attributes.flags;
			}
		}

		public Builder(AudioAttributes audioAttributes) {}

		public Builder setUsage(int usage) {
			this.usage = usage;
			return this;
		}

		public Builder setFlags(int flags, int mask) {
			this.flags = (this.flags & ~mask) | (flags & mask);
			return this;
		}

		public VibrationAttributes build() {
			return new VibrationAttributes(usage, flags);
		}
	}
}
