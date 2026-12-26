package org.jellyfin.androidtv.ui.playback

import android.media.AudioFormat
import android.os.Build
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime
import androidx.media3.exoplayer.audio.AudioSink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.BuildConfig
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.util.appendCodeBlock
import org.jellyfin.androidtv.util.buildMarkdown
import org.jellyfin.androidtv.util.profile.createDeviceProfileReport
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.clientLogApi
import org.jellyfin.sdk.model.ServerVersion
import org.jellyfin.sdk.model.api.BaseItemDto
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import timber.log.Timber
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Measures how much work a video is for the device, to compare ways of playing it. Only for the videos with the tag [TAG]: it shows
 * the numbers while they play, and at the end it sends them to the logs of the server.
 */
@OptIn(UnstableApi::class)
class PlaybackStats(
	private val player: ExoPlayer,
	private val parent: FrameLayout,
	private val api: ApiClient,
	private val item: BaseItemDto,
) : AnalyticsListener, KoinComponent {
	companion object {
		const val TAG = "stats"

		/** Not measured: the first seconds also have the work of filling the buffer. */
		private const val WARM_UP = 30_000L

		/** What is enough to compare. */
		private const val ENOUGH = 180_000L

		/** The videos measured since the app was opened, to have them next to the present one. */
		private val measured = linkedMapOf<UUID, String>()
		private var capabilitiesSent = false
	}

	private class Moment(val time: Long, val position: Long, val playing: Boolean, val work: Device.Work)

	private val context = parent.context
	private val device = Device()
	private val opened = SystemClock.elapsedRealtime()

	private var sound: Format? = null
	private var soundDecoder: String? = null
	private var soundTrack: AudioSink.AudioTrackConfig? = null
	private var picture: Format? = null
	private var pictureDecoder: String? = null
	private var error: String? = null

	private var firstPicture = 0L
	private var moving = 0L
	private var ready = false
	private var skipped = false

	private var played = 0L
	private var waited = 0L
	private var frozen = 0L
	private var cuts = 0
	private var waits = 0

	private var counters: DecoderCounters? = null
	private var shown = 0
	private var shownBefore = 0
	private var dropped = 0
	private var droppedBefore = 0
	private var droppedEarly = 0
	private var droppedTogether = 0

	private var last: Moment? = null
	private val total = Device.Sum()
	private var recent = Device.Sum()
	private var part = Device.Sum()
	private var partDropped = 0
	private val parts = StringBuilder("second  all%  capacity%  MHz  ${device.names.joinToString("  ") { "$it%" }}  dropped\n")

	private val view = TextView(context).apply {
		setBackgroundColor(0xB0000000.toInt())
		setTextColor(-1)
		textSize = 14f
		val space = dp(8)
		setPadding(space, space, space, space)
	}

	init {
		player.addAnalyticsListener(this)
		parent.addView(view, FrameLayout.LayoutParams(dp(460), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
			setMargins(dp(40), dp(24), 0, 0)
		})
	}

	private val loop = ProcessLifecycleOwner.get().lifecycleScope.launch(Dispatchers.Main) {
		while (true) {
			val work = withContext(Dispatchers.IO) { device.work() }
			measure(Moment(SystemClock.elapsedRealtime(), player.currentPosition, player.isPlaying, work))
			view.text = text()
			delay(1000)
		}
	}

	private fun dp(size: Int) = (size * parent.resources.displayMetrics.density).roundToInt()

	private fun measure(now: Moment) {
		val before = last
		last = now
		countFrames()
		if (before == null) return

		val time = now.time - before.time
		if (player.playbackState == Player.STATE_BUFFERING && player.playWhenReady) waited += time
		val jumped = skipped
		skipped = false
		if (!before.playing || !now.playing || jumped) return

		val advanced = now.position - before.position
		if (advanced > 0 && moving == 0L) moving = now.time - opened
		if (advanced < time / 2) frozen += time - advanced.coerceAtLeast(0)
		played += time
		if (played <= WARM_UP) {
			droppedEarly = dropped
			partDropped = dropped
			return
		}

		recent = Device.Sum().apply { add(before.work, now.work, time) }
		total.add(before.work, now.work, time)
		part.add(before.work, now.work, time)
		if (part.time >= 10_000) endPart()
	}

	private fun endPart() {
		if (part.time == 0L) return
		parts.append("${played / 1000}  ${number(device.use(part))}  ${number(device.capacity(part))}  ${part.megahertz ?: "-"}  ")
			.append(part.processes.joinToString("  ") { number(device.use(it, part.time)) }).append("  ${dropped - partDropped}\n")
		part = Device.Sum()
		partDropped = dropped
	}

	/** The player starts counting again each time that it starts the picture. */
	private fun countFrames() {
		val now = player.videoDecoderCounters ?: return
		now.ensureUpdated()
		if (now !== counters) {
			counters = now
			shownBefore = shown
			droppedBefore = dropped
		}
		shown = shownBefore + now.renderedOutputBufferCount
		dropped = droppedBefore + now.droppedBufferCount
		droppedTogether = maxOf(droppedTogether, now.maxConsecutiveDroppedBufferCount)
	}

	/** Whether the sound leaves the device as it is, for the television to decode it. */
	private val undecoded get() = soundTrack?.let { it.encoding != AudioFormat.ENCODING_PCM_16BIT && it.encoding != AudioFormat.ENCODING_PCM_FLOAT } ?: false

	private fun name(format: Format?) = when (format?.sampleMimeType) {
		MimeTypes.AUDIO_AAC -> "AAC"
		MimeTypes.AUDIO_E_AC3 -> "E-AC3"
		else -> format?.sampleMimeType?.substringAfter('/')?.uppercase()
	}

	private val stopped get() = ((waited + frozen) / 1000).toInt()

	private fun text() = buildString {
		appendLine(item.name)
		val channels = when (val count = sound?.channelCount) {
			6 -> "5.1"
			8 -> "7.1"
			else -> "$count.0"
		}
		val decoder = when {
			undecoded -> R.string.playback_stats_television
			soundDecoder?.startsWith("ffmpeg") == true -> R.string.playback_stats_app
			else -> R.string.playback_stats_device
		}
		appendLine(error ?: if (soundTrack == null) "…" else context.getString(decoder, "${name(sound)} $channels"))
		if (played <= WARM_UP) appendLine(context.getString(R.string.playback_stats_soon, ((WARM_UP - played) / 1000).toInt()))
		else appendLine(context.getString(R.string.playback_stats_processor, device.capacity(recent), device.capacity(total)))
		appendLine(context.getString(R.string.playback_stats_frames, dropped, shown + dropped))
		appendLine(context.getString(R.string.playback_stats_cuts, cuts, stopped))
		for ((id, text) in measured) if (id != item.id) appendLine(text)
		append(context.getString(if (played < ENOUGH) R.string.playback_stats_going else R.string.playback_stats_enough, (played / 1000).toInt(), (ENOUGH / 1000).toInt()))
	}

	fun finish() {
		if (!loop.isActive) return
		loop.cancel()
		countFrames()
		endPart()
		player.removeAnalyticsListener(this)
		parent.removeView(view)

		val report = report()
		if (total.time > 0) measured[item.id] = context.getString(R.string.playback_stats_summary, item.name, device.capacity(total), dropped, cuts, stopped)

		// Once is enough to know what the device can decode
		val capabilities = !capabilitiesSent
		capabilitiesSent = true
		ProcessLifecycleOwner.get().lifecycleScope.launch(Dispatchers.IO) {
			runCatching {
				api.clientLogApi.logFile(report)
				if (capabilities) api.clientLogApi.logFile(createDeviceProfileReport(context.applicationContext, get<UserPreferences>(), get<ServerVersion>()))
			}.onFailure { Timber.w(it, "The server doesn't have the numbers of the video") }
		}
	}

	private fun number(value: Double) = String.format(Locale.ROOT, "%.1f", value)

	private fun report() = buildMarkdown {
		fun line(name: String, value: Any?) = appendLine("- $name: $value")

		appendLine("---")
		appendLine("client: Jellyfin for Android TV")
		appendLine("client_version: ${BuildConfig.VERSION_NAME}")
		appendLine("type: playback_stats")
		appendLine("format: markdown")
		appendLine("---")
		appendLine()
		line("Video", item.name)
		line("Device", "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE}")
		line("Sound", "${name(sound)}, ${sound?.channelCount} channels, ${sound?.sampleRate} Hz, ${sound?.language}, track ${sound?.id}")
		line("Decoded by", if (undecoded) "the television (encoding ${soundTrack?.encoding})" else soundDecoder)
		line("Picture", "${name(picture)} ${picture?.width}x${picture?.height} at ${picture?.frameRate}")
		line("Decoded by", pictureDecoder)
		line("Error", error)
		line("First picture", "$firstPicture ms, moving after $moving ms")
		line("Played", "${played / 1000} s, measured ${total.time / 1000} s of them")
		line("Work", "${number(device.use(total))} % of ${device.cores} processors at ${total.megahertz} MHz of ${device.fastest?.div(1000)}: ${number(device.capacity(total))} % of what they can do")
		for ((index, name) in device.names.withIndex()) line(name, "${number(device.use(total.processes[index], total.time))} %")
		line("Frames", "$shown shown, $dropped dropped, $droppedTogether together at most, ${dropped - droppedEarly} of them once measuring")
		line("Frames ready before their time", counters?.run { if (videoFrameProcessingOffsetCount == 0) null else "${totalVideoFrameProcessingOffsetUs / videoFrameProcessingOffsetCount / 1000} ms" })
		line("Sound cuts", cuts)
		line("Waits", "$waits, $waited ms with the first one")
		line("Frozen", "$frozen ms")
		appendCodeBlock("", parts.toString())
	}

	override fun onPositionDiscontinuity(eventTime: EventTime, oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
		skipped = true
	}

	override fun onPlaybackStateChanged(eventTime: EventTime, state: Int) {
		// After a skip it always has to wait
		if (state == Player.STATE_BUFFERING && ready && !skipped) waits++
		if (state == Player.STATE_READY) ready = true
	}

	override fun onRenderedFirstFrame(eventTime: EventTime, output: Any, renderTimeMs: Long) {
		if (firstPicture == 0L) firstPicture = SystemClock.elapsedRealtime() - opened
	}

	override fun onAudioInputFormatChanged(eventTime: EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) {
		sound = format
	}

	override fun onAudioDecoderInitialized(eventTime: EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
		soundDecoder = decoderName
	}

	override fun onAudioTrackInitialized(eventTime: EventTime, audioTrackConfig: AudioSink.AudioTrackConfig) {
		soundTrack = audioTrackConfig
	}

	override fun onAudioUnderrun(eventTime: EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
		cuts++
	}

	override fun onVideoInputFormatChanged(eventTime: EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) {
		picture = format
	}

	override fun onVideoDecoderInitialized(eventTime: EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
		pictureDecoder = decoderName
	}

	override fun onPlayerError(eventTime: EventTime, error: PlaybackException) {
		this.error = "${error.errorCodeName}: ${error.cause?.message}"
	}

	/**
	 * What the processors do. In Android 5 the decoders of the device work in another process, mediaserver, so the work of the app alone
	 * says nothing. Newer versions only let an app see its own.
	 */
	private class Device {
		/** In the units of the system since it started, except [speed]: the sum of the speeds in kHz that it has had, and how many. */
		class Work(val all: Long?, val processes: List<Long>, val speed: Pair<Long, Long>?)

		class Sum {
			var time = 0L
			var all: Long? = null
			var processes = List(NAMES.size) { 0L }
			private var speed = 0L
			private var speeds = 0L
			val megahertz get() = if (speeds == 0L) null else speed / speeds / 1000

			fun add(from: Work, to: Work, time: Long) {
				this.time += time
				if (from.all != null && to.all != null) all = (all ?: 0) + to.all - from.all
				processes = processes.mapIndexed { index, work -> work + (to.processes[index] - from.processes[index]).coerceAtLeast(0) }
				if (from.speed != null && to.speed != null) {
					speed += to.speed.first - from.speed.first
					speeds += to.speed.second - from.speed.second
				}
			}
		}

		private companion object {
			val NAMES = listOf("app", "mediaserver", "surfaceflinger", "system_server")
			const val SPEED = "/sys/devices/system/cpu/cpu0/cpufreq"
		}

		val names = NAMES
		val cores = File("/sys/devices/system/cpu").list().orEmpty().count { it.matches(Regex("cpu\\d+")) }.coerceAtLeast(1)
		val fastest = read("$SPEED/cpuinfo_max_freq")?.trim()?.toLongOrNull()
		private val second = Os.sysconf(OsConstants._SC_CLK_TCK)
		private var speeds = 0L to 0L

		private val files by lazy {
			val all = File("/proc").list().orEmpty().filter { it.all(Char::isDigit) }.map { "/proc/$it/stat" }
				.associateBy { read(it)?.substringAfter('(')?.substringBeforeLast(')') }
			names.map { if (it == "app") "/proc/self/stat" else all[it] }
		}

		private fun read(file: String) = runCatching { File(file).readText() }.getOrNull()

		fun work(): Work {
			// user, nice, system, idle, waiting for a disk, interrupts (two), another machine
			val all = read("/proc/stat")?.substringBefore('\n')?.split(' ')?.mapNotNull { it.toLongOrNull() }
				?.let { it.take(3).sum() + it.drop(5).take(3).sum() }
			val processes = files.map { file -> file?.let(::read)?.substringAfterLast(") ")?.split(' ')?.let { it[11].toLong() + it[12].toLong() } ?: 0 }

			// Each speed and how long it has had it. If the device doesn't say it, the present one
			val history = read("$SPEED/stats/time_in_state")?.lines()?.map { it.split(' ') }?.filter { it.size == 2 }
				?.map { (speed, time) -> speed.toLong() * time.toLong() to time.toLong() }
			val speed = if (!history.isNullOrEmpty()) history.sumOf { it.first } to history.sumOf { it.second }
			else read("$SPEED/scaling_cur_freq")?.trim()?.toLongOrNull()?.let { speeds.first + it to speeds.second + 1 }?.also { speeds = it }

			return Work(all, processes, speed)
		}

		fun use(work: Long, time: Long) = if (time == 0L) 0.0 else 100.0 * work / second / cores * 1000 / time

		/** How busy they are, all together. If it isn't known, how busy the app has them. */
		fun use(sum: Sum) = use(sum.all ?: sum.processes[0], sum.time)

		/** The same, but knowing that at half the speed they do half the work. */
		fun capacity(sum: Sum): Double {
			val speed = sum.megahertz
			return use(sum) * if (speed == null || fastest == null) 1.0 else speed * 1000.0 / fastest
		}
	}
}
