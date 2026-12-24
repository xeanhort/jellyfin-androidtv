package org.jellyfin.androidtv.integration.dream

import android.content.Context
import android.service.dreams.DreamService
import org.jellyfin.androidtv.integration.dream.composable.DreamHost
import org.jellyfin.androidtv.util.withAppLanguage

/**
 * An Android [DreamService] (screensaver) that shows TV series and movies from all libraries.
 * Use `adb shell am start -n "com.android.systemui/.Somnambulator"` to start after changing the
 * default screensaver in the device settings.
 */
class LibraryDreamService : DreamServiceCompat() {
	override fun attachBaseContext(newBase: Context) = super.attachBaseContext(newBase.withAppLanguage())

	override fun onAttachedToWindow() {
		super.onAttachedToWindow()

		isInteractive = false
		isFullscreen = true

		setContent {
			DreamHost()
		}
	}
}
