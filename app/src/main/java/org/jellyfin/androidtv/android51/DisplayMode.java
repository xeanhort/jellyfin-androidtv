package org.jellyfin.androidtv.android51;

/** The only mode of the screen: Android 5.1 can't change it. */
public final class DisplayMode {
	private final int width;
	private final int height;
	private final float refreshRate;

	DisplayMode(int width, int height, float refreshRate) {
		this.width = width;
		this.height = height;
		this.refreshRate = refreshRate;
	}

	public int getModeId() {
		return 0;
	}

	public int getPhysicalWidth() {
		return width;
	}

	public int getPhysicalHeight() {
		return height;
	}

	public float getRefreshRate() {
		return refreshRate;
	}
}
