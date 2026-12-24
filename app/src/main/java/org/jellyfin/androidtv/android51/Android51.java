package org.jellyfin.androidtv.android51;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaDescription;
import android.media.MediaMetadataRetriever;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.Process;
import android.view.ActionMode;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What Android 6 added and the app or its libraries use, for Android 5.1. The build sends their calls here (see
 * android51/src/main/kotlin/Android51.kt): each method has the name of the one it stands for, and its object goes first.
 */
@SuppressWarnings({"deprecation", "unused"})
public final class Android51 {
	static final Map<AudioTrack, Integer> sizes = Collections.synchronizedMap(new WeakHashMap<>());

	private static final Map<Class<?>, String> SERVICES = new HashMap<>();

	static {
		SERVICES.put(android.accounts.AccountManager.class, Context.ACCOUNT_SERVICE);
		SERVICES.put(android.app.ActivityManager.class, Context.ACTIVITY_SERVICE);
		SERVICES.put(android.app.AlarmManager.class, Context.ALARM_SERVICE);
		SERVICES.put(AppOpsManager.class, Context.APP_OPS_SERVICE);
		SERVICES.put(android.app.DownloadManager.class, Context.DOWNLOAD_SERVICE);
		SERVICES.put(android.app.KeyguardManager.class, Context.KEYGUARD_SERVICE);
		SERVICES.put(android.app.NotificationManager.class, Context.NOTIFICATION_SERVICE);
		SERVICES.put(android.app.SearchManager.class, Context.SEARCH_SERVICE);
		SERVICES.put(android.app.UiModeManager.class, Context.UI_MODE_SERVICE);
		SERVICES.put(android.app.job.JobScheduler.class, Context.JOB_SCHEDULER_SERVICE);
		SERVICES.put(android.bluetooth.BluetoothManager.class, Context.BLUETOOTH_SERVICE);
		SERVICES.put(android.content.ClipboardManager.class, Context.CLIPBOARD_SERVICE);
		SERVICES.put(android.hardware.SensorManager.class, Context.SENSOR_SERVICE);
		SERVICES.put(android.hardware.display.DisplayManager.class, Context.DISPLAY_SERVICE);
		SERVICES.put(android.hardware.input.InputManager.class, Context.INPUT_SERVICE);
		SERVICES.put(android.location.LocationManager.class, Context.LOCATION_SERVICE);
		SERVICES.put(AudioManager.class, Context.AUDIO_SERVICE);
		SERVICES.put(android.media.MediaRouter.class, Context.MEDIA_ROUTER_SERVICE);
		SERVICES.put(android.media.session.MediaSessionManager.class, Context.MEDIA_SESSION_SERVICE);
		SERVICES.put(android.media.tv.TvInputManager.class, Context.TV_INPUT_SERVICE);
		SERVICES.put(ConnectivityManager.class, Context.CONNECTIVITY_SERVICE);
		SERVICES.put(android.net.nsd.NsdManager.class, Context.NSD_SERVICE);
		SERVICES.put(android.net.wifi.WifiManager.class, Context.WIFI_SERVICE);
		SERVICES.put(android.os.BatteryManager.class, Context.BATTERY_SERVICE);
		SERVICES.put(android.os.DropBoxManager.class, Context.DROPBOX_SERVICE);
		SERVICES.put(android.os.PowerManager.class, Context.POWER_SERVICE);
		SERVICES.put(android.os.UserManager.class, Context.USER_SERVICE);
		SERVICES.put(android.os.Vibrator.class, Context.VIBRATOR_SERVICE);
		SERVICES.put(android.os.storage.StorageManager.class, Context.STORAGE_SERVICE);
		SERVICES.put(android.telephony.TelephonyManager.class, Context.TELEPHONY_SERVICE);
		SERVICES.put(android.view.LayoutInflater.class, Context.LAYOUT_INFLATER_SERVICE);
		SERVICES.put(android.view.WindowManager.class, Context.WINDOW_SERVICE);
		SERVICES.put(android.view.accessibility.AccessibilityManager.class, Context.ACCESSIBILITY_SERVICE);
		SERVICES.put(android.view.accessibility.CaptioningManager.class, Context.CAPTIONING_SERVICE);
		SERVICES.put(android.view.inputmethod.InputMethodManager.class, Context.INPUT_METHOD_SERVICE);
		SERVICES.put(android.view.textservice.TextServicesManager.class, Context.TEXT_SERVICES_MANAGER_SERVICE);
	}

	private Android51() {}

	/* Services, permissions and resources */

	public static Object getSystemService(Context context, Class<?> type) {
		String name = SERVICES.get(type);
		return name == null ? null : context.getSystemService(name);
	}

	public static int checkSelfPermission(Context context, String permission) {
		return context.checkPermission(permission, Process.myPid(), Process.myUid());
	}

	/** Permissions are given when the app is installed: the answer is known already. */
	public static void requestPermissions(Activity activity, String[] permissions, int code) {
		int[] results = new int[permissions.length];
		for (int i = 0; i < results.length; i++) results[i] = checkSelfPermission(activity, permissions[i]);
		new Handler(activity.getMainLooper()).post(() -> {
			try {
				Method method = activity.getClass().getMethod("onRequestPermissionsResult", int.class, String[].class, int[].class);
				method.invoke(activity, code, permissions, results);
			} catch (ReflectiveOperationException ignored) {
				// It doesn't want to know
			}
		});
	}

	public static void onRequestPermissionsResult(Activity activity, int code, String[] permissions, int[] results) {}

	public static boolean shouldShowRequestPermissionRationale(Activity activity, String permission) {
		return false;
	}

	public static String permissionToOp(String permission) {
		return null;
	}

	public static int noteProxyOpNoThrow(AppOpsManager manager, String op, String proxied) {
		return AppOpsManager.MODE_IGNORED;
	}

	public static int getColor(Context context, int id) {
		return context.getResources().getColor(id);
	}

	public static int getColor(Resources resources, int id, Resources.Theme theme) {
		return resources.getColor(id);
	}

	public static ColorStateList getColorStateList(Resources resources, int id, Resources.Theme theme) {
		return resources.getColorStateList(id);
	}

	public static Network getActiveNetwork(ConnectivityManager manager) {
		NetworkInfo active = manager.getActiveNetworkInfo();
		if (active == null) return null;
		for (Network network : manager.getAllNetworks()) {
			NetworkInfo info = manager.getNetworkInfo(network);
			if (info != null && info.getType() == active.getType() && info.isConnected()) return network;
		}
		return null;
	}

	public static Object readTypedObject(Parcel parcel, Parcelable.Creator<?> creator) {
		return parcel.readInt() != 0 ? creator.createFromParcel(parcel) : null;
	}

	public static void writeTypedObject(Parcel parcel, Parcelable value, int flags) {
		parcel.writeInt(value != null ? 1 : 0);
		if (value != null) value.writeToParcel(parcel, flags);
	}

	/* Drawing */

	/** Compares with a character that no font has. */
	public static boolean hasGlyph(Paint paint, String text) {
		if (text.length() == 1 && Character.isWhitespace(text.charAt(0))) return true;
		String missing = "\uDB3F\uDFFD";
		float width = paint.measureText(text);
		if (width == 0) return false;
		if (text.codePointCount(0, text.length()) > 1) {
			if (width > 2 * paint.measureText("m")) return false;
			float sum = 0;
			for (int i = 0; i < text.length(); ) {
				int count = Character.charCount(text.codePointAt(i));
				sum += paint.measureText(text, i, i + count);
				i += count;
			}
			if (width >= sum) return false;
		}
		if (width != paint.measureText(missing)) return true;
		Rect a = new Rect();
		Rect b = new Rect();
		paint.getTextBounds(missing, 0, missing.length(), a);
		paint.getTextBounds(text, 0, text.length(), b);
		return !a.equals(b);
	}

	/** It is there, but hidden and without an answer. */
	public static boolean setLayoutDirection(Drawable drawable, int direction) {
		try {
			Drawable.class.getMethod("setLayoutDirection", int.class).invoke(drawable, direction);
			return true;
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}

	public static Drawable getForeground(View view) {
		return view instanceof FrameLayout ? ((FrameLayout) view).getForeground() : null;
	}

	public static void setForeground(View view, Drawable drawable) {
		if (view instanceof FrameLayout) ((FrameLayout) view).setForeground(drawable);
	}

	public static WindowInsets getRootWindowInsets(View view) {
		return null;
	}

	public static CharSequence getAccessibilityClassName(View view) {
		return View.class.getName();
	}

	public static boolean isContextClickable(AccessibilityNodeInfo info) {
		return false;
	}

	public static ActionMode startActionMode(View view, ActionMode.Callback callback, int type) {
		return view.startActionMode(callback);
	}

	public static void invalidateContentRect(ActionMode mode) {
		mode.invalidate();
	}

	public static void dispatchProvideStructure(View view, ViewStructure structure) {}

	public static void dispatchProvideStructure(ViewGroup view, ViewStructure structure) {}

	public static int getBreakStrategy(TextView view) {
		return 0;
	}

	public static void setBreakStrategy(TextView view, int strategy) {}

	public static int getHyphenationFrequency(TextView view) {
		return 0;
	}

	public static void setHyphenationFrequency(TextView view, int frequency) {}

	public static void setCompoundDrawableTintList(TextView view, ColorStateList tint) {}

	public static void setCompoundDrawableTintMode(TextView view, PorterDuff.Mode mode) {}

	public static DisplayMode getMode(Display display) {
		Point size = new Point();
		display.getRealSize(size);
		return new DisplayMode(size.x, size.y, display.getRefreshRate());
	}

	public static DisplayMode[] getSupportedModes(Display display) {
		return new DisplayMode[]{getMode(display)};
	}

	/* Playback */

	public static AudioDeviceInfo[] getDevices(AudioManager manager, int flags) {
		return new AudioDeviceInfo[0];
	}

	public static void registerAudioDeviceCallback(AudioManager manager, AudioDeviceCallback callback, Handler handler) {}

	public static void unregisterAudioDeviceCallback(AudioManager manager, AudioDeviceCallback callback) {}

	public static boolean isStreamMute(AudioManager manager, int stream) {
		return manager.getStreamVolume(stream) == 0;
	}

	public static int media3Version() {
		return Math.max(Build.VERSION.SDK_INT, Build.VERSION_CODES.M);
	}

	/** Media3 asks for sound already written before it starts. What it asked for until 1.8 is enough if there can't be any. */
	public static boolean soundReady(boolean written, boolean rendererReady) {
		return written || (rendererReady && DolbyTrack.waiting());
	}

	public static int getBufferSizeInFrames(AudioTrack track) {
		Integer size = sizes.get(track);
		return size == null ? 0 : size;
	}

	public static PlaybackParams getPlaybackParams(AudioTrack track) {
		return new PlaybackParams();
	}

	public static void setPlaybackParams(AudioTrack track, PlaybackParams params) {}

	public static boolean setPreferredDevice(AudioTrack track, AudioDeviceInfo device) {
		return false;
	}

	public static void setOnFrameRenderedListener(MediaCodec codec, OnFrameRenderedListener listener, Handler handler) {}

	public static int getErrorCode(MediaCodec.CodecException exception) {
		return 0;
	}

	public static int getMaxSupportedInstances(MediaCodecInfo.CodecCapabilities capabilities) {
		return 1;
	}

	public static Uri getMediaUri(MediaDescription description) {
		return null;
	}

	public static MediaDescription.Builder setMediaUri(MediaDescription.Builder builder, Uri uri) {
		return builder;
	}

	public static void setDataSource(MediaMetadataRetriever retriever, MediaDataSource source) {
		throw new IllegalArgumentException("Android 5.1 can't read from there");
	}

	private static final float[] VALUES = new float[9];

	/**
	 * Where a view is in its window, for Compose, which asks for it for every one of its views on every frame. Up to
	 * Android 9 it multiplies two whole matrices for each move of each parent: here the moves are just added up.
	 */
	public static void matrixToWindow(View view, float[] matrix, int[] location) {
		// x' = a·x + c·y + tx, y' = b·x + d·y + ty
		float a = 1, b = 0, c = 0, d = 1, tx = 0, ty = 0;
		while (true) {
			Matrix own = view.getMatrix();
			if (!own.isIdentity()) {
				own.getValues(VALUES);
				float sx = VALUES[Matrix.MSCALE_X], kx = VALUES[Matrix.MSKEW_X], ky = VALUES[Matrix.MSKEW_Y], sy = VALUES[Matrix.MSCALE_Y];
				float a2 = sx * a + kx * b, b2 = ky * a + sy * b, c2 = sx * c + kx * d, d2 = ky * c + sy * d;
				float x2 = sx * tx + kx * ty + VALUES[Matrix.MTRANS_X], y2 = ky * tx + sy * ty + VALUES[Matrix.MTRANS_Y];
				a = a2; b = b2; c = c2; d = d2; tx = x2; ty = y2;
			}

			tx -= view.getScrollX();
			ty -= view.getScrollY();
			ViewParent parent = view.getParent();
			if (!(parent instanceof View)) break;
			tx += view.getLeft();
			ty += view.getTop();
			view = (View) parent;
		}
		view.getLocationInWindow(location);

		Arrays.fill(matrix, 0);
		matrix[0] = a; matrix[1] = b; matrix[4] = c; matrix[5] = d;
		matrix[12] = tx + location[0]; matrix[13] = ty + location[1];
		matrix[10] = matrix[15] = 1;
	}
}
