package moe.telecom.neto.sdk

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Animate only the incoming page, so the outgoing page no longer handles Back or input. */
@Composable
fun NetoPageEntrance(key: Any, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
    }
    Box(modifier.fillMaxSize().graphicsLayer {
        alpha = 0.55f + 0.45f * progress.value
        translationY = 8.dp.toPx() * (1f - progress.value)
    }) { content() }
}
