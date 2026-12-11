package ai.antigem.ui.dual

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Duo: the small confirm/choose cards of the lower screen, composed in place.
 *
 * They are not [androidx.compose.ui.window.Dialog]s on purpose: the workbench's windows are attached dialogs (type
 * 2005) so that Popups and Toasts work on the lower screen, and a Dialog (a type-2 window) would crash with
 * "Window Context's window type is 2, while LayoutParams' type is set to 2005".
 */
@Composable
internal fun DuoModalCard(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            // a tap on the card must not dismiss it
            modifier = Modifier.widthIn(max = 560.dp).padding(24.dp).clickable(enabled = false) {},
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                content()
            }
        }
    }
}

@Composable
internal fun DuoAttachmentCard(onImage: () -> Unit, onFile: () -> Unit, onDismiss: () -> Unit) {
    DuoModalCard(title = "添加附件", onDismiss = onDismiss) {
        Text(
            "图片会以图片形式发送；文件按路径交给 agent。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onImage) { Text("图片") }
            Button(onClick = onFile) { Text("文件") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    }
}

@Composable
internal fun DuoRenameCard(initialTitle: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(initialTitle) }
    DuoModalCard(title = "重命名会话", onDismiss = onDismiss) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("取消") }
            TextButton(onClick = {
                val next = title.trim()
                if (next.isNotEmpty()) onSave(next)
                onDismiss()
            }) { Text("保存") }
        }
    }
}

@Composable
internal fun DuoRowActionsCard(
    title: String,
    archived: Boolean,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    DuoModalCard(title = title.ifBlank { "New Chat" }, onDismiss = onDismiss) {
        Text("会话操作", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(onClick = onRename) { Text("重命名") }
            TextButton(onClick = onArchive) { Text(if (archived) "取消归档" else "归档") }
            TextButton(onClick = onDelete) { Text("删除") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    }
}

@Composable
internal fun DuoDeleteCard(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    DuoModalCard(title = "删除会话", onDismiss = onDismiss) {
        Text(
            "「${title.ifBlank { "New Chat" }}」会被删除，无法撤销。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("取消") }
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text("删除") }
        }
    }
}

/** The lower screen's one modal at a time. */
internal sealed interface DuoModal {
    data object Attach : DuoModal
    data class Actions(val id: String, val title: String, val archived: Boolean) : DuoModal
    data class Rename(val id: String, val title: String) : DuoModal
    data class Delete(val id: String, val title: String) : DuoModal
}
