package com.example.ui.assistant

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.assistant.AssistantPreferences
import com.example.domain.assistant.AssistantAction
import com.example.domain.assistant.AssistantBridge
import com.example.ui.theme.QrSwiftTokens
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Draws the draggable assistant drop above the whole app and opens the chat screen when it is tapped.
 * The drop can be dragged anywhere; its position is remembered.
 */
@Composable
fun AssistantLayer(
    viewModel: AssistantViewModel,
    preferences: AssistantPreferences,
    bridge: AssistantBridge,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = QrSwiftTokens.colors.accent
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var fx by remember { mutableFloatStateOf(AssistantPreferences.DEFAULT_X) }
    var fy by remember { mutableFloatStateOf(AssistantPreferences.DEFAULT_Y) }

    LaunchedEffect(Unit) {
        val saved = preferences.orbPosition.first()
        fx = saved.first
        fy = saved.second
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (!open) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val orbBox = with(density) { (56.dp * 1.7f).toPx() }
                val maxX = (with(density) { maxWidth.toPx() } - orbBox).coerceAtLeast(0f)
                val maxY = (with(density) { maxHeight.toPx() } - orbBox).coerceAtLeast(0f)
                AiOrb(
                    accent = accent,
                    modifier = Modifier
                        .offset { IntOffset((fx * maxX).roundToInt(), (fy * maxY).roundToInt()) }
                        .pointerInput(Unit) { detectTapGestures(onTap = { open = true }) }
                        .pointerInput(maxX, maxY) {
                            detectDragGestures(
                                onDragEnd = { scope.launch { preferences.saveOrbPosition(fx, fy) } }
                            ) { change, drag ->
                                change.consume()
                                if (maxX > 0f) fx = (fx + drag.x / maxX).coerceIn(0f, 1f)
                                if (maxY > 0f) fy = (fy + drag.y / maxY).coerceIn(0f, 1f)
                            }
                        }
                        .testTag("assistant_orb")
                )
            }
        } else {
            AssistantScreen(
                viewModel = viewModel,
                onClose = { open = false },
                onAction = { action ->
                    when (action) {
                        is AssistantAction.OpenGenerator -> { open = false; bridge.openGenerator(action.content) }
                        is AssistantAction.OpenBulk -> { open = false; bridge.openBulk(action.items) }
                    }
                },
                onShowMessage = onShowMessage
            )
        }
    }
}
