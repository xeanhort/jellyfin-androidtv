package org.jellyfin.androidtv.android51;

/** Android 5.1 doesn't list its audio devices: there are none of these. */
public final class AudioDeviceInfo {
	private AudioDeviceInfo() {}

	public int getId() {
		return 0;
	}

	public int getType() {
		return 0;
	}

	public boolean isSink() {
		return true;
	}

	public int[] getChannelCounts() {
		return new int[0];
	}

	public int[] getEncodings() {
		return new int[0];
	}
}
