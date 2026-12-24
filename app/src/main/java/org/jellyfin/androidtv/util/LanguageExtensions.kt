package org.jellyfin.androidtv.util

import android.content.Context
import android.content.res.Configuration
import org.jellyfin.androidtv.BuildConfig
import java.util.Locale

/**
 * This context in the language of the `jellyfin.language` property, for devices that don't offer it. Without the property it's the
 * language of the device, as always.
 */
fun Context.withAppLanguage(): Context {
	if (BuildConfig.LANGUAGE.isEmpty()) return this

	val locale = Locale.forLanguageTag(BuildConfig.LANGUAGE)
	// For what is written without a context
	Locale.setDefault(locale)

	return createConfigurationContext(Configuration().apply {
		// Before Android 7 it starts as 1, which would replace the size chosen in the device
		fontScale = 0f
		setLocale(locale)
	})
}
