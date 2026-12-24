package org.jellyfin.androidtv.android51;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

public final class AudioTrackBuilder {
	private AudioAttributes attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build();
	private AudioFormat format;
	private int size;
	private int mode = AudioTrack.MODE_STREAM;
	private int session = AudioManager.AUDIO_SESSION_ID_GENERATE;

	public AudioTrackBuilder setAudioAttributes(AudioAttributes attributes) {
		this.attributes = attributes;
		return this;
	}

	public AudioTrackBuilder setAudioFormat(AudioFormat format) {
		this.format = format;
		return this;
	}

	public AudioTrackBuilder setBufferSizeInBytes(int size) {
		this.size = size;
		return this;
	}

	public AudioTrackBuilder setTransferMode(int mode) {
		this.mode = mode;
		return this;
	}

	public AudioTrackBuilder setSessionId(int session) {
		this.session = session;
		return this;
	}

	public AudioTrack build() {
		boolean dolby = format.getEncoding() == AudioFormat.ENCODING_AC3 || format.getEncoding() == AudioFormat.ENCODING_E_AC3;
		AudioTrack track = dolby ? new DolbyTrack(attributes, format, size, mode, session) : new AudioTrack(attributes, format, size, mode, session);
		int channels = Integer.bitCount(format.getChannelMask());
		int sample;
		switch (format.getEncoding()) {
			case AudioFormat.ENCODING_PCM_8BIT:
				sample = 1;
				break;
			case AudioFormat.ENCODING_PCM_16BIT:
				sample = 2;
				break;
			case AudioFormat.ENCODING_PCM_FLOAT:
				sample = 4;
				break;
			default: // compressed sound: a frame is a byte
				sample = 1;
				channels = 1;
		}
		Android51.sizes.put(track, size / Math.max(1, sample * channels));
		return track;
	}
}
