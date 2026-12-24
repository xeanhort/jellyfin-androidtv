package org.jellyfin.androidtv.ui.browsing

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.androidtv.data.repository.ItemRepository
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemDtoQueryResult
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.TimerInfoDto
import org.jellyfin.sdk.model.api.TimerInfoDtoQueryResult
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.koin.android.ext.android.inject
import timber.log.Timber

/**
 * The free services that get a row of their own, by what is after the "·" in the name of their channels.
 */
private val channelServices = mapOf(
	"Pluto" to "Pluto TV",
	"Samsung" to "Samsung TV Plus",
	"Rakuten" to "Rakuten TV",
)

/**
 * The channels in rows: first those that aren't favorites or from a service in [channelServices], then a row with all the channels of
 * each service. Without the channels, the first row asks for them itself.
 */
fun getLiveTvChannelRows(channels: List<BaseItemDto>?, otherChannels: String): List<BrowseRowDef> {
	if (channels == null) return listOf(BrowseRowDef(otherChannels, BrowsingUtils.createLiveTVChannelsRequest(false)))

	val services = channels.groupBy { channelServices[it.name?.substringAfterLast('·', "")?.trim()] }
	val others = services[null].orEmpty().filterNot { it.userData?.isFavorite == true }

	return buildList {
		if (others.isNotEmpty()) add(BrowseRowDef(otherChannels, others))
		for (service in channelServices.values) services[service]?.let { add(BrowseRowDef(service, it)) }
	}
}

fun EnhancedBrowseFragment.getLiveTvRecordingsAndTimers(
	callback: (recordings: BaseItemDtoQueryResult, timers: TimerInfoDtoQueryResult, channels: List<BaseItemDto>?) -> Unit,
	errorCallback: (exception: Throwable) -> Unit,
) {
	val api by inject<ApiClient>()

	lifecycleScope.launch {
		runCatching {
			val recordings = async(Dispatchers.IO) {
				api.liveTvApi.getRecordings(
					fields = ItemRepository.itemFields,
					enableImages = true,
					limit = 40,
				).content
			}

			val timers = async(Dispatchers.IO) {
				api.liveTvApi.getTimers().content
			}

			val channels = async(Dispatchers.IO) {
				runCatching {
					api.liveTvApi.getLiveTvChannels(addCurrentProgram = false).content.items
				}.onFailure { Timber.w(it, "Failed to get Live TV channels") }.getOrNull()
			}

			Triple(recordings.await(), timers.await(), channels.await())
		}.fold(
			onSuccess = { (recordings, timers, channels) -> callback(recordings, timers, channels) },
			onFailure = { exception -> errorCallback(exception) }
		)
	}
}

fun EnhancedBrowseFragment.getLiveTvTimers(
	callback: (timers: TimerInfoDtoQueryResult) -> Unit,
	errorCallback: (exception: Throwable) -> Unit,
) {
	val api by inject<ApiClient>()

	lifecycleScope.launch {
		runCatching {
			withContext(Dispatchers.IO) {
				api.liveTvApi.getTimers().content
			}
		}.fold(
			onSuccess = { timers -> callback(timers) },
			onFailure = { exception -> errorCallback(exception) }
		)
	}
}

fun getTimerProgramInfo(timer: TimerInfoDto): BaseItemDto {
	val programInfo = timer.programInfo ?: BaseItemDto(
		id = requireNotNull(timer.id?.toUUIDOrNull()),
		channelName = timer.channelName,
		name = timer.name.orEmpty(),
		type = BaseItemKind.PROGRAM,
		timerId = timer.id,
		seriesTimerId = timer.seriesTimerId,
		startDate = timer.startDate,
		endDate = timer.endDate,
		mediaType = MediaType.UNKNOWN,
	)
	return programInfo.copy(
		locationType = LocationType.VIRTUAL,
	)
}
