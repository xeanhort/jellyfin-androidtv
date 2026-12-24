package org.jellyfin.androidtv.ui.background

import android.graphics.drawable.ColorDrawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import org.jellyfin.androidtv.R
import org.jellyfin.androidtv.data.service.BackgroundService
import org.koin.compose.koinInject
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
private fun rememberThemeBackground(): ImageBitmap? {
	val context = LocalContext.current
	return remember(context.theme) {
		val attributes = context.theme.obtainStyledAttributes(intArrayOf(R.attr.defaultBackground))
		val drawable = attributes.getDrawable(0)
		attributes.recycle()

		if (drawable is ColorDrawable) drawable.toBitmap(1, 1).asImageBitmap()
		else drawable?.toBitmap()?.asImageBitmap()
	}
}

/**
 * The [background], or the one of the theme without it. A new one fades in on top of the last one.
 *
 * AnimatedContent looks the same, but it draws what fades in on a layer as big as the screen first, for every frame.
 */
@Composable
private fun FadingBackground(background: ImageBitmap?, blur: Boolean) {
	val themeBackground = rememberThemeBackground()
	val filter = ColorFilter.tint(colorResource(R.color.background_filter), BlendMode.SrcAtop)
	val fade = remember { Animatable(1f) }
	var current by remember { mutableStateOf(background) }
	var last by remember { mutableStateOf<ImageBitmap?>(null) }

	LaunchedEffect(background) {
		if (background == current) return@LaunchedEffect

		last = current
		fade.snapTo(0f)
		current = background
		fade.animateTo(1f, tween(durationMillis = (BackgroundService.TRANSITION_DURATION.inWholeMilliseconds / 2).toInt()))
		last = null
	}

	Canvas(
		modifier = Modifier
			.fillMaxSize()
			.then(if (blur) Modifier.blur(10.dp) else Modifier)
	) {
		fun draw(image: ImageBitmap?, alpha: Float) {
			val bitmap = image ?: themeBackground
			if (bitmap == null) return drawRect(Color.Black, alpha = alpha)

			// Like ContentScale.Crop
			val visible = bitmap.visibleSize(size)
			drawImage(
				image = bitmap,
				srcOffset = IntOffset((bitmap.width - visible.width) / 2, (bitmap.height - visible.height) / 2),
				srcSize = visible,
				dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
				alpha = alpha,
				colorFilter = filter.takeIf { image != null },
			)
		}

		if (size.isEmpty()) return@Canvas
		if (fade.value < 1f) draw(last, 1f)
		draw(current, fade.value)
	}
}

private fun ImageBitmap.visibleSize(screen: Size): IntSize {
	val scale = max(screen.width / width, screen.height / height)
	return IntSize(
		width = (screen.width / scale).roundToInt().coerceIn(1, width),
		height = (screen.height / scale).roundToInt().coerceIn(1, height),
	)
}

@Composable
fun AppBackground() {
	val backgroundService = koinInject<BackgroundService>()
	val currentBackground by backgroundService.currentBackground.collectAsState()
	val blurBackground by backgroundService.blurBackground.collectAsState()
	val enabled by backgroundService.enabled.collectAsState()

	if (enabled) FadingBackground(currentBackground, blurBackground)
}
