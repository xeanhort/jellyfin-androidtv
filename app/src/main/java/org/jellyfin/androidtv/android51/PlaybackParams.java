package org.jellyfin.androidtv.android51;

/** The speed is changed by Media3 itself: a track of Android 5.1 always plays at its own. */
public final class PlaybackParams {
	private float speed = 1;
	private float pitch = 1;

	public PlaybackParams allowDefaults() {
		return this;
	}

	public PlaybackParams setAudioFallbackMode(int mode) {
		return this;
	}

	public PlaybackParams setSpeed(float speed) {
		this.speed = speed;
		return this;
	}

	public PlaybackParams setPitch(float pitch) {
		this.pitch = pitch;
		return this;
	}

	public float getSpeed() {
		return speed;
	}

	public float getPitch() {
		return pitch;
	}
}
