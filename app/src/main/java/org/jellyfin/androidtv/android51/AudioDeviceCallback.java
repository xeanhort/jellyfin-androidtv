package org.jellyfin.androidtv.android51;

public abstract class AudioDeviceCallback {
	public void onAudioDevicesAdded(AudioDeviceInfo[] added) {}

	public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {}
}
