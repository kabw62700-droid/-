package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.VaultKey
import com.example.data.model.AiProviderOption
import com.example.data.model.ChatMessage
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanOnPrimary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.viewmodel.MediaPreviewState
import com.example.ui.viewmodel.SaraViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: SaraViewModel,
    onNavigateToVault: () -> Unit
) {
    val activeWsId by viewModel.activeWorkspaceId.collectAsStateWithLifecycle()
    val allMessages by viewModel.allMessages.collectAsStateWithLifecycle()
    val allMemory by viewModel.allMemory.collectAsStateWithLifecycle()
    val selectedProvider by viewModel.selectedProvider.collectAsStateWithLifecycle()
    val isSending by viewModel.isChatSending.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val providerNotice by viewModel.providerNotice.collectAsStateWithLifecycle()
    val configuredKeys by viewModel.configuredVaultKeys.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()

    val messages = remember(allMessages, activeWsId) { allMessages.filter { it.workspaceId == activeWsId } }
    val activeMemoryCount = remember(allMemory, activeWsId) { allMemory.count { it.workspaceId == activeWsId && it.enabled } }

    var input by remember { mutableStateOf("") }
    var showMediaSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingReply) {
        if (messages.isNotEmpty() || streamingReply != null) {
            listState.animateScrollToItem((messages.size).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Multi-AI Provider Selector Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AiProviderOption.entries.forEach { option ->
                val isConfigured = when (option) {
                    AiProviderOption.GEMINI_FIREBASE -> true
                    AiProviderOption.OPENAI -> VaultKey.OPENAI_API_KEY in configuredKeys
                    AiProviderOption.DEEPSEEK -> VaultKey.DEEPSEEK_API_KEY in configuredKeys
                    AiProviderOption.GROQ -> VaultKey.GROQ_API_KEY in configuredKeys
                    AiProviderOption.CUSTOM -> VaultKey.CUSTOM_AI_URL in configuredKeys
                }
                FilterChip(
                    selected = selectedProvider == option,
                    onClick = { viewModel.selectProvider(option) },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isConfigured) EmeraldSuccess else AmberWarning)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(option.labelAr, style = MaterialTheme.typography.labelMedium)
                        }
                    },
                    modifier = Modifier.testTag("provider_chip_${option.id}")
                )
            }
        }

        // Memory + Media quick strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = IndigoContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onNavigateToVault)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "الذاكرة النشطة: $activeMemoryCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianSurfaceHigh,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            viewModel.resetMediaState()
                            showMediaSheet = true
                        }
                        .testTag("open_media_gen_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = "توليد وسائط", tint = CyanPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("صور / فيديو", style = MaterialTheme.typography.labelSmall, color = CyanPrimary)
                    }
                }
            }
        }

        // Honest Not Configured / Error Banner
        AnimatedVisibility(visible = providerNotice != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .border(1.dp, AmberWarning.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp),
                color = AmberContainer
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = providerNotice.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onNavigateToVault) {
                        Text("الخزنة", color = AmberWarning)
                    }
                }
            }
        }

        // Message List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && streamingReply == null) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "محادثة فورية متعددة النماذج",
                        subtitle = "ابدأ باستخدام Gemini المدمج مباشرةً، أو أضف مفاتيح OpenAI وDeepSeek وGroq وخادمك الخاص في الخزنة المشفّرة."
                    )
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(msg = msg)
                }
            }
            if (streamingReply != null) {
                item(key = "streaming") {
                    Surface(
                        modifier = Modifier.widthIn(max = 320.dp),
                        shape = RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp),
                        color = ObsidianSurfaceHigh,
                        border = androidx.compose.foundation.BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = CyanPrimary)
                                Spacer(Modifier.width(6.dp))
                                Text(selectedProvider.labelAr, style = MaterialTheme.typography.labelSmall, color = CyanPrimary)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = streamingReply!!.ifBlank { "جارٍ التفكير..." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Composer
        Surface(
            color = ObsidianSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("اكتب رسالتك إلى ${selectedProvider.labelAr}...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                    shape = RoundedCornerShape(18.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedContainerColor = ObsidianSurfaceHigh,
                        unfocusedContainerColor = ObsidianSurfaceHigh
                    )
                )
                IconButton(
                    onClick = {
                        val text = input
                        input = ""
                        viewModel.sendChatMessage(text)
                    },
                    enabled = input.isNotBlank() && !isSending,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(if (input.isNotBlank() && !isSending) CyanPrimary else ObsidianSurfaceHigh)
                        .testTag("chat_send_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = CyanPrimary)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "إرسال",
                            tint = if (input.isNotBlank()) CyanOnPrimary else TextTertiary
                        )
                    }
                }
            }
        }
    }

    if (showMediaSheet) {
        MediaGenerationSheet(
            mediaState = mediaState,
            customImageConfigured = VaultKey.CUSTOM_IMAGE_URL in configuredKeys,
            customVideoConfigured = VaultKey.CUSTOM_VIDEO_URL in configuredKeys,
            onGenerateImage = { prompt, useCustom -> viewModel.generateImage(prompt, useCustom) },
            onGenerateVideo = { prompt -> viewModel.generateVideo(prompt) },
            onGoToVault = {
                showMediaSheet = false
                onNavigateToVault()
            },
            onDismiss = { showMediaSheet = false }
        )
    }
}

@Composable
private fun ChatBubble(msg: ChatMessage) {
    val isUser = msg.role == "user"
    val isSystemError = msg.status == "error"

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        val bg = when {
            isSystemError -> CrimsonContainer
            isUser -> CyanContainer
            else -> ObsidianSurfaceHigh
        }
        val borderColor = when {
            isSystemError -> CrimsonError.copy(alpha = 0.5f)
            isUser -> CyanPrimary.copy(alpha = 0.35f)
            else -> ObsidianBorder
        }
        Surface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            color = bg
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isUser -> "أنت"
                            isSystemError -> "تنبيه النظام"
                            else -> "SARA AI"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSystemError) CrimsonError else CyanPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    if (!isUser) {
                        Text(
                            text = msg.modelName,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = msg.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaGenerationSheet(
    mediaState: MediaPreviewState,
    customImageConfigured: Boolean,
    customVideoConfigured: Boolean,
    onGenerateImage: (String, Boolean) -> Unit,
    onGenerateVideo: (String) -> Unit,
    onGoToVault: () -> Unit,
    onDismiss: () -> Unit
) {
    var prompt by remember { mutableStateOf("") }
    var useCustomImage by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("توليد الصور والفيديو بالذكاء الاصطناعي", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "توليد الصور مدمج عبر Gemini (Nano Banana 2.1)، وتوليد الفيديو يتصل فقط بنقطة النهاية التي تضيفها في الخزنة.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !useCustomImage,
                    onClick = { useCustomImage = false },
                    label = { Text("Gemini مدمج") }
                )
                FilterChip(
                    selected = useCustomImage,
                    onClick = { useCustomImage = true },
                    label = { Text(if (customImageConfigured) "خادم صور مخصص (مُعدّ)" else "خادم صور مخصص (غير مُعدّ)") }
                )
            }

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("وصف الصورة أو الفيديو") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onGenerateImage(prompt, useCustomImage) },
                    enabled = prompt.isNotBlank() && mediaState !is MediaPreviewState.Loading,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = CyanOnPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("توليد صورة")
                }
                OutlinedButton(
                    onClick = { onGenerateVideo(prompt) },
                    enabled = prompt.isNotBlank() && mediaState !is MediaPreviewState.Loading,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (customVideoConfigured) "توليد فيديو" else "فيديو (الخزنة)")
                }
            }

            when (mediaState) {
                MediaPreviewState.Idle -> {}
                MediaPreviewState.Loading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = CyanPrimary)
                        Spacer(Modifier.width(10.dp))
                        Text("جارٍ التوليد الفعلي (قد يستغرق 30-60 ثانية)...", style = MaterialTheme.typography.bodySmall)
                    }
                }
                is MediaPreviewState.ImageBitmap -> {
                    StatusBadge("تم التوليد عبر ${mediaState.modelUsed}", BadgeTone.SUCCESS)
                    Image(
                        bitmap = mediaState.bitmap.asImageBitmap(),
                        contentDescription = "صورة مولّدة بالذكاء الاصطناعي",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                is MediaPreviewState.MediaUrl -> {
                    StatusBadge("تم الاستلام عبر ${mediaState.modelUsed}", BadgeTone.SUCCESS)
                    AsyncImage(
                        model = mediaState.url,
                        contentDescription = "وسائط مولدة",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Text(mediaState.url, style = MaterialTheme.typography.bodySmall, color = CyanPrimary)
                }
                is MediaPreviewState.NotConfigured -> {
                    StatusBadge("غير مُعدّ", BadgeTone.WARNING)
                    Text(mediaState.messageAr, style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                    TextButton(onClick = onGoToVault) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("فتح الخزنة المشفّرة")
                    }
                }
                is MediaPreviewState.Error -> {
                    StatusBadge("تعذّر التوليد", BadgeTone.ERROR)
                    Text(mediaState.messageAr, style = MaterialTheme.typography.bodySmall, color = CrimsonError)
                }
            }
        }
    }
}
