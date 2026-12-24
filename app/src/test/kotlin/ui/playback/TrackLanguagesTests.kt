package org.jellyfin.androidtv.ui.playback

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.androidtv.data.compat.VideoOptions
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.SubtitlePlaybackMode

class TrackLanguagesTests : FunSpec({
	val languages = TrackLanguages(listOf("cat", "spa", "eng"), listOf("cat", "spa", "und"))
	val official = TrackLanguages(emptyList(), emptyList())

	fun track(type: MediaStreamType, index: Int, language: String?, default: Boolean = false, forced: Boolean = false) =
		mockk<MediaStream> {
			every { this@mockk.type } returns type
			every { this@mockk.index } returns index
			every { this@mockk.language } returns language
			every { isDefault } returns default
			every { isForced } returns forced
		}

	fun sound(index: Int, language: String?, default: Boolean = false) = track(MediaStreamType.AUDIO, index, language, default)
	fun subtitles(index: Int, language: String?, forced: Boolean = false) = track(MediaStreamType.SUBTITLE, index, language, forced = forced)

	fun source(vararg tracks: MediaStream, sound: Int?, subtitles: Int? = null) = mockk<MediaSourceInfo> {
		every { mediaStreams } returns tracks.toList()
		every { defaultAudioStreamIndex } returns sound
		every { defaultSubtitleStreamIndex } returns subtitles
	}

	fun TrackLanguages.chosen(
		source: MediaSourceInfo,
		sound: Int? = null,
		subtitles: Int? = null,
		mode: SubtitlePlaybackMode? = SubtitlePlaybackMode.SMART,
	) = VideoOptions().run {
		audioStreamIndex = sound
		subtitleStreamIndex = subtitles
		choose(this, source, mode)
		audioStreamIndex to subtitleStreamIndex
	}

	test("the first language that there is wins, whatever the server says") {
		val all = arrayOf(sound(1, "eng", default = true), sound(2, "spa"), sound(3, "cat"))
		languages.chosen(source(*all, sound = 1)) shouldBe (3 to null)
		languages.chosen(source(*all, sound = 2)) shouldBe (3 to null)
		languages.chosen(source(sound(1, "eng", default = true), sound(2, "spa"), sound = 1)) shouldBe (2 to null)
		languages.chosen(source(sound(1, "jpn", default = true), sound(2, "eng"), sound = 1)) shouldBe (2 to null)
	}

	test("two-letter and regional codes are the same languages") {
		languages.chosen(source(sound(1, "en"), sound(2, "es-ES"), sound = 1)) shouldBe (2 to null)
		languages.chosen(source(sound(1, "es"), sound(2, "ca"), sound = 1)) shouldBe (2 to null)
		languages.chosen(source(sound(1, "ES"), sound(2, "eng"), sound = 1)) shouldBe (null to null)
	}

	test("a language that the server already starts with is left to it") {
		languages.chosen(source(sound(1, "spa"), sound(2, "cat", default = true), sound(3, "cat"), sound = 3)) shouldBe (null to null)
	}

	test("the default track of a language goes before the others") {
		languages.chosen(source(sound(1, "eng"), sound(2, "spa"), sound(3, "spa", default = true), sound = 1)) shouldBe (3 to null)
	}

	test("without any of the languages the server decides") {
		languages.chosen(source(sound(1, "jpn"), sound(2, null), sound = 1)) shouldBe (null to null)
		languages.chosen(source(sound = null)) shouldBe (null to null)
	}

	test("sound that is understood only has forced subtitles") {
		languages.chosen(source(sound(1, "cat"), subtitles(2, "spa"), sound = 1, subtitles = 2)) shouldBe (null to -1)
		languages.chosen(source(sound(1, null), subtitles(2, "spa"), sound = 1, subtitles = 2)) shouldBe (null to -1)
		languages.chosen(source(sound(1, "eng"), sound(2, "spa"), subtitles(3, "spa"), sound = 1, subtitles = 3)) shouldBe (2 to -1)
	}

	test("the forced subtitles are those of the sound, or else in another language that is understood") {
		val forced = arrayOf(subtitles(2, "spa", forced = true), subtitles(3, "cat", forced = true), subtitles(4, "eng", forced = true), subtitles(5, "spa"))
		languages.chosen(source(sound(1, "cat"), *forced, sound = 1, subtitles = 5)) shouldBe (null to 3)
		languages.chosen(source(sound(1, "spa"), *forced, sound = 1, subtitles = 5)) shouldBe (null to 2)
		languages.chosen(source(sound(1, "cat"), forced[0], forced[3], sound = 1, subtitles = 5)) shouldBe (null to 2)
		languages.chosen(source(sound(1, "cat"), forced[2], forced[3], sound = 1, subtitles = 5)) shouldBe (null to -1)
	}

	test("other subtitles of the server stay") {
		languages.chosen(source(sound(1, "eng"), subtitles(2, "spa"), sound = 1, subtitles = 2)) shouldBe (null to null)
		languages.chosen(source(sound(1, "spa"), subtitles(2, "spa", forced = true), sound = 1, subtitles = 2)) shouldBe (null to null)
		languages.chosen(source(sound(1, "cat"), subtitles(2, "spa"), sound = 1, subtitles = -1)) shouldBe (null to null)
	}

	test("only the smart mode of the subtitles changes with the sound") {
		val source = source(sound(1, "eng"), sound(2, "cat"), subtitles(3, "spa"), sound = 1, subtitles = 3)
		languages.chosen(source) shouldBe (2 to -1)
		SubtitlePlaybackMode.entries.filter { it != SubtitlePlaybackMode.SMART }.forEach { languages.chosen(source, mode = it) shouldBe (2 to null) }
		languages.chosen(source, mode = null) shouldBe (2 to null)
	}

	test("tracks that are already set stay") {
		val source = source(sound(1, "eng"), sound(2, "cat"), subtitles(3, "spa"), sound = 2, subtitles = 3)
		languages.chosen(source, sound = 1) shouldBe (1 to null)
		languages.chosen(source, subtitles = 3) shouldBe (null to 3)
	}

	test("only sound that was chosen by hand goes on in the next episode") {
		val source = source(sound(1, "spa"), sound(2, "eng"), sound(3, null), sound = 1)
		languages.languageToKeep(source, 1) shouldBe null
		languages.languageToKeep(source, 2) shouldBe "eng"
		languages.languageToKeep(source, 3) shouldBe null
		languages.languageToKeep(source, 9) shouldBe null
	}

	test("without languages everything is left to the server") {
		val source = source(sound(1, "eng"), sound(2, "cat"), subtitles(3, "spa"), sound = 1, subtitles = 3)
		official.chosen(source) shouldBe (null to null)
		official.languageToKeep(source, 1) shouldBe "eng"
	}
})
