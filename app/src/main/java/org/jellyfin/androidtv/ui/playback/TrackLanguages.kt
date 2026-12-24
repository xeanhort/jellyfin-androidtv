package org.jellyfin.androidtv.ui.playback

import org.jellyfin.androidtv.BuildConfig
import org.jellyfin.androidtv.data.compat.VideoOptions
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.SubtitlePlaybackMode
import java.util.Locale

/**
 * Chooses the tracks that a video starts with the first time. After that the server remembers them, but before it only knows one
 * language for the sound and one for the subtitles, and it adds subtitles to the sound in any other language.
 *
 * All the languages are three-letter codes, and "und" is a track without one.
 *
 * @param sound The languages for the sound, in order. Empty to leave it to the server
 * @param understood The languages that only need forced subtitles. Empty to leave it to the server
 */
class TrackLanguages(
	private val sound: List<String>,
	private val understood: List<String>,
) {
	companion object {
		/**
		 * The languages of the build, from `jellyfin.sound` and `jellyfin.understood`
		 */
		@JvmStatic
		val instance = TrackLanguages(BuildConfig.SOUND_LANGUAGES.toCodes(), BuildConfig.UNDERSTOOD_LANGUAGES.toCodes())

		private fun String.toCodes() = split(',').map { it.trim() }.filter { it.isNotEmpty() }
	}

	private val MediaStream.code: String
		get() {
			val code = language?.substringBefore('-')?.lowercase(Locale.ROOT).orEmpty()
			return when (code.length) {
				0 -> "und"
				2 -> runCatching { Locale(code).isO3Language }.getOrDefault(code)
				else -> code
			}
		}

	private fun MediaSourceInfo.tracks(type: MediaStreamType) = mediaStreams.orEmpty().filter { it.type == type }

	/**
	 * The sound in the first of the languages that there is
	 */
	private fun List<MediaStream>.preferred(): List<MediaStream> {
		val code = sound.firstOrNull { code -> any { it.code == code } }
		return filter { it.code == code }
	}

	/**
	 * Sets the tracks in [options] that aren't set yet, when the server would choose others
	 *
	 * @param subtitleMode What the user has chosen for the subtitles. Only the smart mode depends on the language of the sound
	 */
	fun choose(options: VideoOptions, source: MediaSourceInfo, subtitleMode: SubtitlePlaybackMode?) {
		val sounds = source.tracks(MediaStreamType.AUDIO)
		val preferred = sounds.preferred()

		// Between the tracks of a language the server takes one that the device can play, so it only gets a track if it had another language
		if (options.audioStreamIndex == null && preferred.isNotEmpty() && preferred.none { it.index == source.defaultAudioStreamIndex }) {
			options.audioStreamIndex = (preferred.firstOrNull { it.isDefault } ?: preferred.first()).index
		}

		if (subtitleMode != SubtitlePlaybackMode.SMART) return

		val index = options.audioStreamIndex ?: source.defaultAudioStreamIndex
		val code = sounds.firstOrNull { it.index == index }?.code
		val subtitles = source.tracks(MediaStreamType.SUBTITLE)
		val starting = subtitles.firstOrNull { it.index == source.defaultSubtitleStreamIndex }

		if (options.subtitleStreamIndex == null && starting?.isForced == false && code in understood) {
			val forced = subtitles.filter { it.isForced }
			options.subtitleStreamIndex = (listOf(code) + understood)
				.firstNotNullOfOrNull { wanted -> forced.firstOrNull { it.code == wanted } }
				?.index ?: -1
		}
	}

	/**
	 * The language to go on with in the next episode: the one of the sound with [index], if it had to be chosen by hand
	 */
	fun languageToKeep(source: MediaSourceInfo, index: Int): String? {
		val sounds = source.tracks(MediaStreamType.AUDIO)
		val playing = sounds.firstOrNull { it.index == index } ?: return null

		return playing.language.takeIf { playing !in sounds.preferred() }
	}
}
