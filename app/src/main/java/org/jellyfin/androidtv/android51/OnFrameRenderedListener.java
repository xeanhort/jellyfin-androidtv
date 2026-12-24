package org.jellyfin.androidtv.android51;

import android.media.MediaCodec;

public interface OnFrameRenderedListener {
	void onFrameRendered(MediaCodec codec, long presentationTimeUs, long nanoTime);
}
