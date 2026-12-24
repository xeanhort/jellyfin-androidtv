package org.jellyfin.androidtv.util

import android.content.Context
import android.text.format.DateFormat
import org.jellyfin.androidtv.R
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Suppress("DEPRECATION")
val Context.locale: Locale
	get() = when {
		AndroidVersion.isAtLeastN -> resources.configuration.getLocales().get(0)
		else -> resources.configuration.locale
	}

@JvmOverloads
fun Context.getDateFormatter(
	style: FormatStyle = FormatStyle.SHORT
): DateTimeFormatter = DateTimeFormatter
	.ofLocalizedDateTime(style)
	.withLocale(locale)

@JvmOverloads
fun Context.getTimeFormatter(
	style: FormatStyle = FormatStyle.SHORT
): DateTimeFormatter = when {
	// Android 5 uses 12 hours in every language, unless 24 are chosen in the device. The clock on top goes by the language
	!AndroidVersion.isAtLeastN && DateFormat.is24HourFormat(this) -> DateTimeFormatter.ofPattern("H:mm", locale)
	else -> DateTimeFormatter
		.ofLocalizedTime(style)
		.withLocale(locale)
}

/**
 * "in 3 hours" or "3 hours ago". The system's text ([android.text.format.DateUtils]) doesn't exist in all the languages on Android 5.
 */
fun Context.getRelativeTime(time: LocalDateTime): String {
	val minutes = Duration.between(LocalDateTime.now(), time).toMinutes()
	val length = abs(minutes).toInt()
	val text = when {
		length < 60 -> getQuantityString(R.plurals.minutes, length)
		length < 24 * 60 -> getQuantityString(R.plurals.hours, (length / 60f).roundToInt())
		else -> getQuantityString(R.plurals.days, (length / 60f / 24f).roundToInt())
	}

	return getString(if (minutes < 0) R.string.time_ago else R.string.time_ahead, text)
}
