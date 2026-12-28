package com.utc.color.blockads.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

private const val TabMillis = 320
private const val TabFadeOutMillis = 120
private val TabEasing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

/**
 * The new tab slides in from the side it lies on while the old one gives way and fades. Both move
 * only part of the width, so the two pages never sit side by side at full opacity.
 */
internal fun tabSlide(forward: Boolean): ContentTransform {
    val side = if (forward) 1 else -1
    return ContentTransform(
        targetContentEnter = slideInHorizontally(tween(TabMillis, easing = TabEasing)) { side * it / 3 } +
            fadeIn(tween(TabMillis - TabFadeOutMillis, delayMillis = TabFadeOutMillis / 2)),
        initialContentExit = slideOutHorizontally(tween(TabMillis, easing = TabEasing)) { -side * it / 6 } +
            fadeOut(tween(TabFadeOutMillis)),
        sizeTransform = SizeTransform(clip = false),
    )
}

/** Content of the tab [selected] in [AppContentTabs], with the same motion as the bottom tabs. */
@Composable
fun AppTabContent(selected: Int, modifier: Modifier = Modifier, content: @Composable (tab: Int) -> Unit) {
    AnimatedContent(
        targetState = selected,
        modifier = modifier,
        transitionSpec = { tabSlide(forward = targetState > initialState) },
        label = "tab",
    ) { content(it) }
}
