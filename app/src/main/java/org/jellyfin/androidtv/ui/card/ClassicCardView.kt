package org.jellyfin.androidtv.ui.card

import android.content.Context
import android.graphics.Rect
import android.view.KeyEvent
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import org.jellyfin.androidtv.databinding.ViewCardClassicBinding
import org.jellyfin.androidtv.preference.UserPreferences
import org.jellyfin.androidtv.preference.constant.WatchedIndicatorBehavior
import org.jellyfin.androidtv.ui.itemhandling.BaseRowItem
import org.jellyfin.androidtv.ui.itemhandling.GridButtonBaseRowItem
import org.jellyfin.androidtv.ui.presentation.BaseRowItemDisplayConfig
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.getActivity
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaType
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The card of CardPresenter made of plain views, for Android 9 and older. It looks the same, but going through a grid
 * takes the main thread several times less than with a ComposeView per card.
 */
class ClassicCardView(context: Context) : LinearLayout(context), KoinComponent {
	private val binding = ViewCardClassicBinding.inflate(LayoutInflater.from(context), this)
	private val api by inject<ApiClient>()
	private val userPreferences by inject<UserPreferences>()

	init {
		orientation = VERTICAL
		isFocusable = true
		isFocusableInTouchMode = true
		binding.card.clipToOutline = true

		setOnLongClickListener {
			context.getActivity()?.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MENU)) ?: false
		}
	}

	override fun hasOverlappingRendering() = false

	override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
		super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
		// The texts that don't fit move while the card is selected
		isSelected = gainFocus
	}

	internal fun bind(item: BaseRowItem, config: BaseRowItemDisplayConfig, aspectRatio: Float, heightDp: Int, showInfo: Boolean) {
		val density = resources.displayMetrics.density
		val height = (heightDp * density).roundToInt()
		val width = (heightDp * aspectRatio * density).roundToInt()
		val size = binding.card.layoutParams
		if (size.width != width || size.height != height) binding.card.updateLayoutParams {
			this.width = width
			this.height = height
		}

		bindImage(item, config, aspectRatio, width, height)
		bindState(item.baseItem)

		val title = item.getCardName(context)
		binding.title.show(title?.takeIf { showInfo })
		binding.subtitle.show(item.getSubText(context)?.takeIf { showInfo })
		binding.name.show(title?.takeIf { !showInfo && item.showCardInfoOverlay && item.baseItem != null })
	}

	fun unbind() = binding.image.setImageDrawable(null)

	private fun bindImage(item: BaseRowItem, config: BaseRowItemDisplayConfig, aspectRatio: Float, width: Int, height: Int) {
		val image = config.image
		val button = (item as? GridButtonBaseRowItem)?.gridButton?.imageRes

		// Without an image, an icon in the middle
		val icon = if (image == null && button == null) (min(width, height) * 0.4f).roundToInt() else null
		if (icon == null) binding.image.setPadding(0, 0, 0, 0)
		else binding.image.setPadding((width - icon) / 2, (height - icon) / 2, (width - icon) / 2, (height - icon) / 2)
		binding.image.scaleType = if (image == null) ImageView.ScaleType.FIT_CENTER else config.scaleType ?: ImageView.ScaleType.CENTER_CROP

		binding.image.load(
			url = image?.getUrl(api, maxWidth = width, maxHeight = height),
			blurHash = image?.blurHash,
			placeholder = if (image == null) ContextCompat.getDrawable(context, button ?: config.iconRes) else null,
			aspectRatio = aspectRatio.toDouble(),
		)
	}

	private fun bindState(item: BaseItemDto?) {
		val userData = item?.userData
		val behavior = userPreferences[UserPreferences.watchedIndicatorBehavior]
		val showWatched = behavior != WatchedIndicatorBehavior.NEVER && (behavior != WatchedIndicatorBehavior.EPISODES_ONLY || item?.type == BaseItemKind.EPISODE)
		val watched = showWatched && userData?.played == true
		val unwatched = userData?.unplayedItemCount?.takeIf { showWatched && !watched && it > 0 && behavior != WatchedIndicatorBehavior.HIDE_UNWATCHED }
		val progress = userData?.playedPercentage?.takeIf { item.mediaType == MediaType.VIDEO || item.mediaType == MediaType.BOOK }

		binding.recording.isVisible = item?.timerId != null && (item.type == BaseItemKind.LIVE_TV_PROGRAM || item.type == BaseItemKind.PROGRAM)
		binding.favorite.isVisible = userData?.isFavorite == true
		binding.watched.isVisible = watched
		binding.unwatched.show(unwatched?.toString())
		binding.progress.isVisible = progress != null
		if (progress != null) binding.progress.progress = progress.roundToInt()
	}

	private fun TextView.show(value: String?) {
		isVisible = value != null
		text = value
	}
}
