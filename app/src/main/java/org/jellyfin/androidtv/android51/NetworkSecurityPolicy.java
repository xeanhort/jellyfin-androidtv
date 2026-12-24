package org.jellyfin.androidtv.android51;

/** Android 5.1 lets every app use plain HTTP. */
public final class NetworkSecurityPolicy {
	private static final NetworkSecurityPolicy INSTANCE = new NetworkSecurityPolicy();

	public static NetworkSecurityPolicy getInstance() {
		return INSTANCE;
	}

	public boolean isCleartextTrafficPermitted() {
		return true;
	}

	public boolean isCleartextTrafficPermitted(String host) {
		return true;
	}
}
