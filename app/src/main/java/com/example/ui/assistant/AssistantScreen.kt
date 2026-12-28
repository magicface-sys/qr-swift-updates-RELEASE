package com.example.ui.assistant

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.assistant.AssistantAction
import com.example.ui.theme.QrSwiftTokens

private val GlassFill = Color.White.copy(alpha = 0.08f)
private val GlassBorder = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.06f)))

/** Full-screen BigBee Picker Assistant: animated glowing 3D chat. */
@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    onClose: () -> Unit,
    onAction: (AssistantAction) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = QrSwiftTokens.colors.accent
    val state by viewModel.state.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var showModelDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    BackHandler(onBack = onClose)

    LaunchedEffect(state.notice) {
        state.notice?.let { onShowMessage(it); viewModel.consumeNotice() }
    }
    LaunchedEffect(state.messages.size, state.isThinking) {
        listState.animateScrollToItem((state.messages.size + if (state.isThinking) 1 else 0).coerceAtLeast(1) - 1)
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.attachPhoto(uri)
    }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importModel(uri)
    }

    Box(modifier = modifier.fillMaxSize().testTag("assistant_screen")) {
        AiGlowBackground(accent = accent)
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AiOrb(accent = accent, orbSize = 26.dp, modifier = Modifier.size(44.dp))
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Text("BigBee Picker AI", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        if (state.modelInstalled) "Local AI model \u2022 private" else "On-device tools \u2022 private",
                        style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f)
                    )
                }
                IconButton(onClick = viewModel::clearChat) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Clear chat", tint = Color.White.copy(alpha = 0.85f))
                }
                IconButton(onClick = { showModelDialog = true }, modifier = Modifier.testTag("assistant_settings")) {
                    Icon(Icons.Outlined.Settings, contentDescription = "AI model settings", tint = Color.White.copy(alpha = 0.85f))
                }
                IconButton(onClick = onClose, modifier = Modifier.testTag("assistant_close")) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White)
                }
            }

            // Messages
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.messages, key = { it.id }) { message ->
                    MessageBubble(message, accent, onAction)
                }
                if (state.isThinking) item(key = "thinking") { ThinkingBubble(state.thinkingLabel, accent) }
            }

            // Quick prompts
            if (state.messages.size <= 1 && !state.isThinking) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "qr banao for https://example.com",
                        "Is photo se container IDs nikalo",
                        "Product ka price aur expiry batao",
                        "Scan nahi ho raha, kya karun?"
                    ).forEach { prompt ->
                        GlassChip(prompt) { input = prompt }
                    }
                }
            }

            // Attached photo preview
            state.attachedPhoto?.let { bmp ->
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(), contentDescription = "Attached photo", contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    )
                    Text(
                        "Photo attached. Likhiye kya karna hai.", color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(start = 10.dp)
                    )
                    IconButton(onClick = viewModel::removePhoto) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove photo", tint = Color.White)
                    }
                }
            }

            // Input row
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlowIconButton(onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, accent = accent, tag = "assistant_attach") {
                    Icon(Icons.Outlined.Image, contentDescription = "Attach photo", tint = Color.White)
                }
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(GlassFill)
                        .border(BorderStroke(1.dp, GlassBorder), RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (input.isEmpty()) {
                        Text("Kuch bhi puchhiye\u2026", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.bodyMedium)
                    }
                    BasicTextField(
                        value = input, onValueChange = { input = it },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                        cursorBrush = SolidColor(Color.White), maxLines = 4,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Default),
                        modifier = Modifier.fillMaxWidth().testTag("assistant_input")
                    )
                }
                GlowIconButton(
                    onClick = { viewModel.send(input); input = "" }, accent = accent, tag = "assistant_send", strong = true
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send", tint = Color.White)
                }
            }
        }
    }

    if (showModelDialog) {
        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = { Text("Local AI model") },
            text = {
                Column {
                    Text(
                        if (state.modelInstalled) "Model installed (${state.modelSizeMb} MB). Free-form chat is on and runs fully on your phone."
                        else "Bina model ke bhi QR, container, product aur photo tasks chalte hain. Free-form sawal-jawab ke liye ek MediaPipe `.task` " +
                            "model file (jaise Gemma 2B/3 ki .task file) import karein. Ye badi file hoti hai (1-3 GB); Wi-Fi par download karke yahan chunein.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    state.modelImportMb?.let {
                        Spacer(Modifier.height(10.dp))
                        Text("Importing\u2026 $it MB", style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { modelPicker.launch(arrayOf("*/*")) }, enabled = state.modelImportMb == null) {
                    Text(if (state.modelInstalled) "Replace model" else "Import model file")
                }
            },
            dismissButton = {
                Row {
                    if (state.modelInstalled) TextButton(onClick = { viewModel.removeModel(); showModelDialog = false }) { Text("Remove") }
                    TextButton(onClick = { showModelDialog = false }) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, accent: Color, onAction: (AssistantAction) -> Unit) {
    val shape = RoundedCornerShape(
        topStart = 20.dp, topEnd = 20.dp,
        bottomStart = if (message.fromUser) 20.dp else 6.dp, bottomEnd = if (message.fromUser) 6.dp else 20.dp
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start) {
        Column(
            modifier = Modifier.widthIn(max = 320.dp).clip(shape)
                .background(
                    if (message.fromUser) Brush.linearGradient(listOf(accent, AiViolet)) else Brush.linearGradient(listOf(GlassFill, GlassFill))
                )
                .border(BorderStroke(1.dp, GlassBorder), shape)
                .padding(12.dp)
        ) {
            message.photo?.let {
                Image(
                    bitmap = it, contentDescription = "Photo", contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.height(8.dp))
            }
            Text(message.text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            message.qrPreview?.let {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).padding(6.dp)) {
                    Image(bitmap = it, contentDescription = "QR preview", modifier = Modifier.size(150.dp).testTag("assistant_qr_preview"))
                }
            }
            message.actions.forEach { action ->
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(AiCyan.copy(alpha = 0.9f), accent)))
                        .clickable { onAction(action) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("assistant_action")
                ) {
                    Text(action.label, color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ThinkingBubble(label: String, accent: Color) {
    val t = rememberInfiniteTransition(label = "think")
    val dot by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Restart), label = "dot")
    Row(
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(GlassFill)
            .border(BorderStroke(1.dp, GlassBorder), RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { i ->
            val phase = ((dot + i * 0.2f) % 1f)
            val scale = 0.6f + 0.6f * kotlin.math.abs(kotlin.math.sin(phase * Math.PI.toFloat()))
            Box(
                Modifier.padding(end = 5.dp).size((8 * scale).dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(accent, AiCyan)))
            )
        }
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun GlassChip(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(GlassFill)
            .border(BorderStroke(1.dp, GlassBorder), RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) { Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium) }
}

@Composable
private fun GlowIconButton(
    onClick: () -> Unit,
    accent: Color,
    tag: String,
    strong: Boolean = false,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier.size(46.dp).clip(CircleShape)
            .background(if (strong) Brush.linearGradient(listOf(accent, AiViolet)) else Brush.linearGradient(listOf(GlassFill, GlassFill)))
            .border(BorderStroke(1.dp, GlassBorder), CircleShape)
            .clickable(onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center
    ) { content() }
}
