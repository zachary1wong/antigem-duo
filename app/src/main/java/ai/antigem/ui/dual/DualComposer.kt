package ai.antigem.ui.dual

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ai.antigem.domain.model.AiModel
import ai.antigem.domain.model.ModelFamily
import ai.antigem.ui.chat.ChatViewModel
import ai.antigem.ui.components.ChatInputBar

/**
 * Duo: the lower screen's composer.
 *
 * This is the upstream [ChatInputBar] - not a look-alike - so the workbench gets everything the upper screen's bar has
 * (model pill, thinking pill, attachments with upload progress, dictation and voice notes, the queued-messages card,
 * the stop button while streaming). The only thing Duo adds on top is the dsh app-command interception: `/model`,
 * `/settings`, `/mcp` and `/new` open their screens instead of being sent as text.
 *
 * @param conversationKey the chat the draft belongs to ("new" before the first message creates one). Every draft is
 *   stored under it in the ViewModel's draft store, which the upper screen's composer shares.
 */
@Composable
fun DualComposer(
    viewModel: ChatViewModel,
    conversationKey: String,
    draft: TextFieldState,
    focusRequester: FocusRequester,
    onOpenModelSelector: () -> Unit,
    onOpenThinkingSelector: () -> Unit,
    /** The workbench opens its own in-place attachment chooser (no Dialog windows on the lower screen). */
    onRequestAttach: () -> Unit,
    /** The lower screen's keyboard is up: the bar shrinks to a compact box just above it. */
    keyboardOpen: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val selectedModelId by viewModel.selectedModelId.collectAsState()
    val enabledModels by viewModel.enabledModels.collectAsState()
    val quotas by viewModel.quotas.collectAsState()
    val thinkingPreference by viewModel.thinkingPreference.collectAsState()
    val isStreaming by viewModel.isStreaming.collectAsState()
    val attachments by viewModel.attachments.collectAsState()
    val isUploadingAttachment by viewModel.isUploadingAttachment.collectAsState()
    val attachmentProgress by viewModel.attachmentProgress.collectAsState()
    val queuedMessages by viewModel.queuedMessages.collectAsState()

    // the workbench's right column doubles as a big editor; ChatInputBar's own expand button toggles it, so it is not
    // an inert control
    var editorExpanded by remember { mutableStateOf(true) }

    // the model the next request goes out with; a chat without one still shows a usable pill
    val model: AiModel = enabledModels.firstOrNull { it.id == selectedModelId || it.key == selectedModelId }
        ?: AiModel(
            id = selectedModelId.ifBlank { "default" },
            displayName = selectedModelId.ifBlank { "选择模型" },
            family = ModelFamily.OTHER,
        )
    val quota = quotas.firstOrNull { it.modelId == selectedModelId }

    // dsh needs its server; the other agents answer their own state through the same bar's own check upstream.
    // Reading it here keeps the button disabled with the same wording the upper screen would show.
    val dshOnScreen = ai.antigem.ui.dsh.dshChatOnScreenNow()
    val isOnline = if (dshOnScreen) !ai.antigem.ui.dsh.dshStateOnScreen().isBlocking else true
    val offlineMessage = if (!dshOnScreen) ai.antigem.i18n.L.chat.screen.serverIsOfflineStartTheServer
    else when (ai.antigem.ui.dsh.dshStateOnScreen()) {
        ai.antigem.data.agent.dsh.DshState.NOT_INSTALLED -> ai.antigem.i18n.L.chat.screen.dshIsNotInstalledOnThe
        ai.antigem.data.agent.dsh.DshState.DISABLED, ai.antigem.data.agent.dsh.DshState.OUTDATED ->
            ai.antigem.i18n.L.chat.screen.restartTheServerToUseDsh
        else -> ai.antigem.i18n.L.chat.screen.theServerIsOfflineStartIt
    }

    Column(modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!editorExpanded || keyboardOpen) Spacer(Modifier.weight(1f))
        ChatInputBar(
            selectedModel = model,
            quota = quota,
            thinkingPreference = thinkingPreference,
            textFieldState = draft,
            onOpenModelSelector = onOpenModelSelector,
            onOpenThinkingSelector = onOpenThinkingSelector,
            isStreaming = isStreaming,
            onSendMessage = { text ->
                // dsh's "/model", "/settings", "/mcp", "/new": the app's screens, not a message
                if (attachments.isEmpty() && ai.antigem.ui.dsh.runDshAppCommand(text) { onOpenModelSelector() }) {
                    viewModel.clearDraft(conversationKey)
                    draft.clearText()
                    return@ChatInputBar
                }
                viewModel.sendMessage(text)
                viewModel.clearDraft(conversationKey)
                draft.clearText()
            },
            onStopStreaming = { viewModel.stopStreaming() },
            attachments = attachments,
            isUploadingAttachment = isUploadingAttachment,
            attachmentProgress = attachmentProgress,
            onRemoveAttachment = { viewModel.removeAttachment(it) },
            onAddAttachment = { viewModel.addAttachment(it) },
            onAttachClick = onRequestAttach,
            onPasteUris = { uris: List<Uri> -> viewModel.addAttachmentsFromUris(uris, context) },
            // dsh cannot take audio: a voice note is transcribed into the box (same as the upper screen)
            speechManager = viewModel.codexVoice,
            voiceNotesAsText = true,
            voiceNotesEnabled = false,
            cascadeId = conversationKey,
            isOnline = isOnline,
            isAuth = true,
            offlineMessage = offlineMessage,
            focusRequester = focusRequester,
            queuedMessages = queuedMessages,
            onSendQueuedNow = { viewModel.sendQueuedNow(it) },
            onDeleteQueued = { viewModel.deleteQueued(it) },
            // the whole right column is the editor while expanded; the bar itself toggles back to a compact box, and
            // with the keyboard up it always is one (a big editor would leave no room to see what is being typed)
            expanded = editorExpanded && !keyboardOpen,
            onExpandedChange = { editorExpanded = it },
            modifier = if (editorExpanded && !keyboardOpen) Modifier.fillMaxWidth().weight(1f)
            else Modifier.fillMaxWidth(),
        )
    }
}
