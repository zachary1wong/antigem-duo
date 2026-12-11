package ai.antigem.ui.dual

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ai.antigem.domain.model.Conversation

/**
 * Duo: the conversation column of the lower screen (the PRD's fixed 35%).
 *
 * The list itself is the app's own [Conversation] data - no second store - with the sidebar's actions the PRD asks
 * for: search, archived view, delete and (as a cheap extra) rename. A long press opens the row's menu because a
 * handheld has no hover to reveal icons.
 *
 * @param streamingId the chat that is streaming right now (it gets the little dot), null when none is.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DualConversationList(
    conversations: List<Conversation>,
    currentId: String?,
    streamingId: String?,
    showArchived: Boolean,
    onShowArchivedChange: (Boolean) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onArchive: (String, Boolean) -> Unit,
    /** The workbench draws the row's menu card itself: no Popup or Dialog windows on the lower screen. */
    onRequestActions: (Conversation) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = remember(conversations, showArchived, query) {
        conversations
            .filter { it.archived == showArchived }
            .filter {
                query.isBlank() ||
                    it.title.contains(query, ignoreCase = true) ||
                    it.subagentTypeName.orEmpty().contains(query, ignoreCase = true)
            }
            .sortedByDescending { it.updatedAt }
    }

    Column(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            singleLine = true,
            placeholder = { Text("搜索会话", style = MaterialTheme.typography.bodySmall) },
            shape = RoundedCornerShape(10.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = !showArchived,
                onClick = { onShowArchivedChange(false) },
                label = { Text("会话 · ${conversations.count { !it.archived }}", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.heightIn(min = 32.dp),
            )
            FilterChip(
                selected = showArchived,
                onClick = { onShowArchivedChange(true) },
                label = { Text("已归档 · ${conversations.count { it.archived }}", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.heightIn(min = 32.dp),
            )
        }
        if (visible.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (query.isBlank()) (if (showArchived) "没有已归档会话" else "还没有会话")
                    else "没有匹配的会话",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(top = 4.dp)) {
                items(visible, key = { it.id }) { conversation ->
                    ConversationRow(
                        conversation = conversation,
                        isCurrent = conversation.id == currentId,
                        isStreaming = conversation.id == streamingId,
                        onClick = { onSelect(conversation.id) },
                        onLongPress = { onRequestActions(conversation) },
                    )
                }
            }
        }
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    isCurrent: Boolean,
    isStreaming: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val background =
        if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.background
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .background(background)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 3.dp, height = 30.dp)
                .background(
                    if (isCurrent) MaterialTheme.colorScheme.primary
                    else androidx.compose.ui.graphics.Color.Transparent
                )
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = conversation.title.ifBlank { "New Chat" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isStreaming) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(7.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                }
            }
            Text(
                text = "${agentLabel(conversation)} · ${relativeTime(conversation.updatedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun agentLabel(conversation: Conversation): String = when (conversation.agent) {
    ai.antigem.domain.model.AgentKind.DSH -> "DeepSeek"
    ai.antigem.domain.model.AgentKind.CLAUDE -> "Claude"
    ai.antigem.domain.model.AgentKind.CODEX -> "Codex"
    ai.antigem.domain.model.AgentKind.OPENCODE -> "OpenCode"
    ai.antigem.domain.model.AgentKind.LOCAL -> "本地"
    ai.antigem.domain.model.AgentKind.AGY -> "Antigravity"
}

/** "刚刚 / 3 分钟前 / 2 小时前 / 昨天 / 09-12"，列表标签用，不追求精确。 */
internal fun relativeTime(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val delta = now - timestamp
    if (delta < 0) return ""
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour
    return when {
        delta < minute -> "刚刚"
        delta < hour -> "${delta / minute} 分钟前"
        delta < day -> "${delta / hour} 小时前"
        delta < 2 * day -> "昨天"
        else -> {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = timestamp }
            val month = (cal.get(java.util.Calendar.MONTH) + 1).toString().padStart(2, '0')
            val dayOfMonth = cal.get(java.util.Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
            "$month-$dayOfMonth"
        }
    }
}
