package org.jellyfin.androidtv.ui.playback

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Has the app decode E-AC3 of one or two channels. With it, a television that gets it undecoded, or that decodes it itself, may
 * stay on the first picture. With more channels it goes on as it was: undecoded if the television takes it.
 */
@OptIn(UnstableApi::class)
class SoundRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
	/** Whether to do it for the next video that is prepared. */
	@Volatile
	var decodeSmallEac3 = true

	private fun decode(format: Format) = decodeSmallEac3 &&
		format.sampleMimeType == MimeTypes.AUDIO_E_AC3 && format.channelCount in 1..2 && FfmpegLibrary.supportsFormat(MimeTypes.AUDIO_E_AC3)

	override fun buildAudioRenderers(
		context: Context,
		extensionRendererMode: Int,
		mediaCodecSelector: MediaCodecSelector,
		enableDecoderFallback: Boolean,
		audioSink: AudioSink,
		eventHandler: Handler,
		eventListener: AudioRendererEventListener,
		out: ArrayList<Renderer>,
	) {
		super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)

		// What the renderer of the device doesn't take goes to the next one, FFmpeg
		out[out.indexOfFirst { it is MediaCodecAudioRenderer }] = object : MediaCodecAudioRenderer(
			context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink
		) {
			override fun supportsFormat(mediaCodecSelector: MediaCodecSelector, format: Format) =
				if (decode(format)) RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE) else super.supportsFormat(mediaCodecSelector, format)
		}
	}
}
