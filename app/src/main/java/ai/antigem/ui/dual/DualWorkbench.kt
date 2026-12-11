package ai.antigem.ui.dual

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.antigem.data.remote.SlashCommandItem
import ai.antigem.data.remote.SlashCommandsCache
import ai.antigem.ui.chat.ChatViewModel

/**
 * Duo: the lower-screen workbench.
 *
 * Hard rule from the PRD: the composer lives *here*, never on the upper screen. Because Android shows the soft
 * keyboard on the display of the focused editor, this field - and therefore the IME - stays on the lower screen while
 * the upper screen keeps the whole chat visible.
 *
 * Layout (1280x960, 4:3): top bar 56dp | 35% conversation column + 65% composer | quick bar 56dp.
 *
 * @param displayId the lower screen, so the terminal and the file explorer open *there* instead of on the upper screen.
 */
@Composable
fun DualWorkbench(
    viewModel: ChatViewModel,
    darkTheme: Boolean,
    displayId: Int = android.view.Display.DEFAULT_DISPLAY,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    remember(context) { DualPrefs.init(context) }

    val conversations by viewModel.conversations.collectAsState()
    val currentConversation by viewModel.currentConversation.collectAsState()
    val selectedModelId by viewModel.selectedModelId.collectAsState()
    val enabledModels by viewModel.enabledModels.collectAsState()
    val thinkingPreference by viewModel.thinkingPreference.collectAsState()
    val isStreaming by viewModel.isStreaming.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val dshCommands by viewModel.dshBackend.slashCommands.collectAsState()
    val hubCommands by SlashCommandsCache.commands.collectAsState()

    var showModelSelector by remember { mutableStateOf(false) }
    var showThinkingSelector by remember { mutableStateOf(false) }
    var showCommandPanel by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }

    // "文件" attaches from the device (the explorer needs the IDE bridge, which a dsh-only setup does not run)
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) viewModel.addAttachmentsFromUris(uris, context)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) viewModel.addAttachmentsFromUris(uris, context)
    }
    // at most one in-place card on the lower screen (rename / delete / attach)
    var modal by remember { mutableStateOf<DuoModal?>(null) }
    // when the composer was last in input mode: switching chats keeps the keyboard only if it was up for the tap
    var keyboardUpAt by remember { mutableStateOf(0L) }

    // back on the lower screen closes the open panel instead of tearing the workbench down
    val backHandler = rememberUpdatedState<() -> Boolean>({
        when {
            modal != null -> { modal = null; true }
            showCommandPanel -> { showCommandPanel = false; true }
            showModelSelector -> { showModelSelector = false; true }
            showThinkingSelector -> { showThinkingSelector = false; true }
            else -> false
        }
    })
    DisposableEffect(Unit) {
        DualWorkbenchState.onBack = { backHandler.value() }
        onDispose { DualWorkbenchState.onBack = null }
    }

    // an agent's question (a questionnaire with options, and possibly an "other" text field) is answered here, on the
    // lower screen, not on the upper one
    val pendingQuestion = remember(messages, currentConversation?.agent) {
        ai.antigem.ui.agents.findPendingQuestion(
            currentConversation?.agent ?: ai.antigem.domain.model.AgentKind.AGY, messages
        )
    }

    LaunchedEffect(DualWorkbenchState.imeHeightPx.intValue) {
        if (DualWorkbenchState.imeHeightPx.intValue > 0) keyboardUpAt = android.os.SystemClock.uptimeMillis()
    }

    // a question takes over the composer area: drop focus so the keyboard gets out of its way
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(pendingQuestion?.toolCall?.id) {
        if (pendingQuestion != null) {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        }
    }

    // the chat the draft belongs to; "new" until the first message creates one
    val conversationKey = currentConversation?.id ?: "new"
    var draftKey by remember { mutableStateOf(conversationKey) }
    val draft = remember { viewModel.getDraft(conversationKey).let { TextFieldState(it.text, it.selection) } }
    val focusRequester = remember { FocusRequester() }

    // switching chats: keep the old chat's text under its own id, then load the new chat's draft
    LaunchedEffect(conversationKey) {
        if (conversationKey != draftKey) {
            viewModel.setDraft(draftKey, TextFieldValue(draft.text.toString(), draft.selection))
            draftKey = conversationKey
            val saved = viewModel.getDraft(conversationKey)
            draft.edit {
                replace(0, length, saved.text)
                selection = saved.selection
            }
        }
    }
    // ... and keep the store in step with what is typed (the upper screen's composer is not composed meanwhile)
    LaunchedEffect(draft) {
        snapshotFlow { TextFieldValue(draft.text.toString(), draft.selection) }.collect { value ->
            viewModel.setDraft(draftKey, value)
            DualWorkbenchState.typing.value = value.text.isNotBlank()
            if (value.text.isNotEmpty()) viewModel.onUserStartedTyping()
        }
    }
    DisposableEffect(Unit) { onDispose { DualWorkbenchState.typing.value = false } }

    val modelLabel = enabledModels.firstOrNull { it.id == selectedModelId || it.key == selectedModelId }
        ?.displayName
        ?: selectedModelId.ifBlank { "选择模型" }

    // every command the current agent has: dsh's own list (the board's "全量") or the hub's, plus the app's own items
    val isDsh = ai.antigem.ui.dsh.isDshChatOnScreen()
    val commandItems = remember(isDsh, dshCommands, hubCommands) {
        val own = if (isDsh) dshCommands else hubCommands
        (ai.antigem.data.remote.PromptExpansion.baseSlashItems() + own).distinctBy { it.name.lowercase() }
    }

    // Same theme object as the chat screen: colours, fonts and shapes must match the upper screen exactly.
    ai.antigem.theme.GeminiTheme(darkTheme = darkTheme) {
        val imePx = DualWorkbenchState.imeHeightPx.value
        val imeBottom = with(LocalDensity.current) { imePx.toDp() }
        Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            // shrinks instead of hiding behind the keyboard: the send button stays reachable while typing
            Column(Modifier.fillMaxSize().padding(bottom = imeBottom)) {
                // while the keyboard is up every pixel goes to the composer: chips and shortcuts step aside
                if (imePx == 0) {
                    WorkbenchTopBar(
                        modelLabel = modelLabel,
                        thinkingLabel = thinkingPreference.displaySummary,
                        listCollapsed = DualPrefs.listCollapsed.value,
                        onPickModel = { showModelSelector = true },
                        onPickThinking = { showThinkingSelector = true },
                        onToggleList = { DualPrefs.setListCollapsed(!DualPrefs.listCollapsed.value) },
                        onNewChat = {
                            viewModel.startNewChat()
                            focusRequester.requestFocus()
                        },
                    )
                    HorizontalDivider()
                }

                Row(Modifier.weight(1f).fillMaxWidth()) {
                    if (DualPrefs.listCollapsed.value) {
                        CollapsedConversationStrip(
                            count = conversations.count { !it.archived },
                            onExpand = { DualPrefs.setListCollapsed(false) },
                        )
                    } else {
                        DualConversationList(
                            conversations = conversations,
                            currentId = currentConversation?.id,
                            streamingId = if (isStreaming) currentConversation?.id else null,
                            showArchived = showArchived,
                            onShowArchivedChange = { showArchived = it },
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onSelect = { id ->
                                // keep typing into the next chat only when this one was being typed into; a plain tap
                                // on the list must not push the keyboard up
                                val wasTyping = android.os.SystemClock.uptimeMillis() - keyboardUpAt < 1500
                                viewModel.selectConversation(id)
                                if (wasTyping) focusRequester.requestFocus()
                            },
                            onArchive = { id, archived -> viewModel.setConversationArchived(id, archived) },
                            onRequestActions = {
                                modal = DuoModal.Actions(it.id, it.title, it.archived)
                            },
                            modifier = Modifier.fillMaxHeight().weight(DUO_LIST_WEIGHT),
                        )
                    }
                    VerticalDivider()
                    Box(Modifier.fillMaxHeight().weight(1f)) {
                        DualComposer(
                            viewModel = viewModel,
                            conversationKey = conversationKey,
                            draft = draft,
                            focusRequester = focusRequester,
                            onOpenModelSelector = { showModelSelector = true },
                            onOpenThinkingSelector = { showThinkingSelector = true },
                            onRequestAttach = { modal = DuoModal.Attach },
                            keyboardOpen = imePx > 0,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (pendingQuestion != null && !DualWorkbenchState.approvalsPending.value) {
                            QuestionPane(
                                question = pendingQuestion,
                                viewModel = viewModel,
                            )
                        }
                        if (showCommandPanel) {
                            DualCommandPanel(
                                items = commandItems,
                                onPick = { item ->
                                    insertCommand(draft, item)
                                    showCommandPanel = false
                                    focusRequester.requestFocus()
                                },
                                onDismiss = { showCommandPanel = false },
                            )
                        }
                        if (showModelSelector) {
                            DualModelPicker(
                                models = enabledModels,
                                selectedId = selectedModelId,
                                onPick = {
                                    viewModel.selectModel(it)
                                    showModelSelector = false
                                },
                                onDismiss = { showModelSelector = false },
                                onOpenProviders = {
                                    showModelSelector = false
                                    ai.antigem.ui.dsh.openDshSettings(ai.antigem.ui.dsh.DshSettingsPage.PROVIDERS)
                                },
                            )
                        }
                        modal?.let { m ->
                            when (m) {
                                DuoModal.Attach -> DuoAttachmentCard(
                                    onImage = { modal = null; imagePicker.launch("image/*") },
                                    onFile = { modal = null; filePicker.launch("*/*") },
                                    onDismiss = { modal = null },
                                )
                                is DuoModal.Actions -> DuoRowActionsCard(
                                    title = m.title,
                                    archived = m.archived,
                                    onRename = { modal = DuoModal.Rename(m.id, m.title) },
                                    onArchive = {
                                        viewModel.setConversationArchived(m.id, !m.archived)
                                        modal = null
                                    },
                                    onDelete = { modal = DuoModal.Delete(m.id, m.title) },
                                    onDismiss = { modal = null },
                                )
                                is DuoModal.Rename -> DuoRenameCard(
                                    initialTitle = m.title,
                                    onSave = { viewModel.renameConversation(m.id, it) },
                                    onDismiss = { modal = null },
                                )
                                is DuoModal.Delete -> DuoDeleteCard(
                                    title = m.title,
                                    onConfirm = { viewModel.deleteConversation(m.id) },
                                    onDismiss = { modal = null },
                                )
                            }
                        }
                        if (showThinkingSelector) {
                            DualThinkingPicker(
                                preference = thinkingPreference,
                                onPick = { viewModel.setThinkingPreference(it) },
                                onDismiss = { showThinkingSelector = false },
                            )
                        }
                    }
                }

                if (imePx == 0) {
                    HorizontalDivider()
                    WorkbenchQuickBar(
                        onCommands = { showCommandPanel = true },
                        onFiles = { filePicker.launch("*/*") },
                        onTerminal = { openTerminal(context) },
                        onSettings = { ai.antigem.ui.dsh.openDshSettings() },
                    )
                }
            }
        }
    }
}

/** 35% of the lower screen's width, per the PRD (expressed as the list : composer weight ratio). */
private const val DUO_LIST_WEIGHT = 0.54f // 0.35 / 0.65

/** The agent's questionnaire, answered on the lower screen: options, multi-select and the free-text "other". */
@Composable
private fun QuestionPane(question: ai.antigem.ui.agents.PendingQuestion, viewModel: ChatViewModel) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.fillMaxSize().padding(4.dp)) {
            ai.antigem.ui.agents.AgentQuestionPanel(
                question = question,
                onSubmit = { responses, summary ->
                    viewModel.submitUserChoices(question.toolCall, question.messageId, responses, summary)
                },
                onSkip = { responses ->
                    viewModel.skipUserChoices(question.toolCall, question.messageId, responses)
                },
                onCancel = { viewModel.cancelUserChoices(question.toolCall, question.messageId) },
            )
        }
    }
}

@Composable
private fun WorkbenchTopBar(
    modelLabel: String,
    thinkingLabel: String,
    listCollapsed: Boolean,
    onPickModel: () -> Unit,
    onPickThinking: () -> Unit,
    onToggleList: () -> Unit,
    onNewChat: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilledTonalButton(onClick = onPickModel) {
            Text(modelLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(onClick = onPickThinking) {
            Text(thinkingLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onToggleList) { Text(if (listCollapsed) "展开列表" else "收起列表") }
        TextButton(onClick = onNewChat) { Text("新建会话") }
    }
}

/** The collapsed column: a 48dp strip that still says how many chats there are and opens the list on a tap. */
@Composable
private fun CollapsedConversationStrip(count: Int, onExpand: () -> Unit) {
    Column(
        modifier = Modifier
            .width(48.dp)
            .fillMaxHeight()
            .clickable(onClick = onExpand)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = "展开会话列表",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(count.toString(), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun WorkbenchQuickBar(
    onCommands: () -> Unit,
    onFiles: () -> Unit,
    onTerminal: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        QuickAction("命令", onCommands)
        QuickAction("文件", onFiles, Icons.Outlined.Folder)
        QuickAction("终端", onTerminal, Icons.Outlined.Terminal)
        Spacer(Modifier.weight(1f))
        QuickAction("设置", onSettings, Icons.Outlined.Settings)
    }
}

@Composable
private fun QuickAction(
    label: String,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    TextButton(onClick = onClick, shape = RoundedCornerShape(10.dp)) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
        } else {
            Text("/", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(2.dp))
        }
        Text(label)
    }
}

/** Puts a command at the end of the draft (with a trailing space when it waits for arguments) and leaves it focused. */
private fun insertCommand(draft: TextFieldState, item: SlashCommandItem) {
    draft.edit {
        val current = toString()
        val separator = if (current.isEmpty() || current.last().isWhitespace()) "" else " "
        val needsArgument = item.argumentHint.isNotBlank()
        val eager = item.command.endsWith(":")
        val inserted = separator + item.command + if (needsArgument || !eager) " " else ""
        replace(0, length, current + inserted)
        placeCursorBeforeCharAt(length)
    }
}

/**
 * Opens the terminal on the *upper* screen.
 *
 * It cannot go to the lower one: that display is a FLAG_PRESENTATION display (`canHostTasks=false`), so an Activity
 * launched there reports "Displayed" and then has no visible window - the app just looks frozen. The lower screen is
 * for the workbench (a Presentation), not for tasks.
 */
private fun openTerminal(context: Context) {
    val intent = Intent(context, ai.antigem.TerminalActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    // start from the Activity when there is one: a window context's startActivity is a background start on Android 10+
    // and the system answers START_CANCELED
    val starter: Context = context.findActivityContext() ?: context
    // explicitly the default display: a launch from the workbench's window otherwise inherits display 2, where the
    // activity reports "Displayed" and then has no visible window at all
    val options = android.app.ActivityOptions.makeBasic().apply {
        setLaunchDisplayId(android.view.Display.DEFAULT_DISPLAY)
    }
    try {
        starter.startActivity(intent, options.toBundle())
    } catch (t: Throwable) {
        try {
            context.startActivity(intent)
        } catch (t2: Throwable) {
            Toast.makeText(context, "无法打开终端", Toast.LENGTH_SHORT).show()
        }
    }
}

/** The Activity behind a (possibly wrapped) context, if any. */
private tailrec fun Context.findActivityContext(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivityContext()
    else -> null
}
