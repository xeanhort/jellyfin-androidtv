package org.jellyfin.androidtv.android51;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.SystemClock;

import java.nio.ByteBuffer;

/**
 * AC3 and E-AC3 sent to the television without decoding. When it is paused, Android 5 plays on with whatever it has or
 * gets, and then starts counting again from zero; its times are wrong too. Media3 worked around it until 1.8, and this
 * does the same: nothing is written unless it plays.
 */
final class DolbyTrack extends AudioTrack {
	private static volatile DolbyTrack latest;

	private long counted;
	private long before;
	private boolean released;

	DolbyTrack(AudioAttributes attributes, AudioFormat format, int size, int mode, int session) {
		super(attributes, format, size, mode, session);
		latest = this;
	}

	/** Whether there is a track that will only take sound once it plays: Media3 can't wait for sound in it to start. */
	static boolean waiting() {
		DolbyTrack track = latest;
		return track != null && track.getPlayState() != PLAYSTATE_PLAYING;
	}

	@Override
	public int write(ByteBuffer sound, int size, int mode) {
		return getPlayState() == PLAYSTATE_PLAYING ? super.write(sound, size, mode) : 0;
	}

	@Override
	public boolean getTimestamp(AudioTimestamp timestamp) {
		return false;
	}

	@Override
	public synchronized int getPlaybackHeadPosition() {
		long now = released ? counted : super.getPlaybackHeadPosition() & 0xFFFFFFFFL;
		if (now < counted) {
			// If it plays and stays at zero it has stopped working: Media3 has to see it to make another one
			if (now == 0 && getPlayState() == PLAYSTATE_PLAYING) return 0;
			before += counted;
		}
		counted = now;
		return (int) (before + counted);
	}

	/** Follows the count until it starts again, so that what plays after the pause is counted too. */
	@Override
	public void pause() {
		super.pause();
		new Thread(() -> {
			for (int i = 0; i < 500 && draining(); i++) SystemClock.sleep(20);
		}, "DolbyTrack").start();
	}

	private synchronized boolean draining() {
		if (released || getPlayState() != PLAYSTATE_PAUSED) return false;
		long start = before;
		getPlaybackHeadPosition();
		return before == start;
	}

	@Override
	public synchronized void flush() {
		super.flush();
		counted = 0;
		before = 0;
	}

	@Override
	public synchronized void release() {
		released = true;
		if (latest == this) latest = null;
		super.release();
	}
}
