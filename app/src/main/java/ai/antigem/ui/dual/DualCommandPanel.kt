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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.StarBorder
import ai.antigem.data.remote.SlashCommandItem

/**
 * Duo: the "/" panel of the lower screen.
 *
 * The same command list the upper screen's popup shows (the agent's own skills and commands, plus the app's), but as a
 * full panel: a search box, a "common" section on top and everything else by name below it. Picking a command only puts
 * it in the composer - it never runs one by accident, which matters on a handheld where the panel opens under a thumb.
 */
@Composable
fun DualCommandPanel(
    items: List<SlashCommandItem>,
    onPick: (SlashCommandItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val favorites = DualPrefs.favoriteCommands.value

    val filtered = remember(items, query) {
        if (query.isBlank()) items else items.filter { item ->
            item.name.contains(query, ignoreCase = true) ||
                item.command.contains(query, ignoreCase = true) ||
                item.description.contains(query, ignoreCase = true)
        }
    }
    // "common" first, in the user's order; a favourite the current agent does not have simply does not show
    val common = remember(filtered, favorites) {
        favorites.mapNotNull { name -> filtered.firstOrNull { it.name.equals(name, ignoreCase = true) } }
            .distinctBy { it.name }
    }
    val rest = remember(filtered, common) {
        val commonNames = common.map { it.name.lowercase() }.toSet()
        filtered.filter { it.name.lowercase() !in commonNames }.sortedBy { it.name.lowercase() }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "斜杠命令",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(end = 12.dp),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    singleLine = true,
                    placeholder = { Text("搜索命令", style = MaterialTheme.typography.bodySmall) },
                    shape = RoundedCornerShape(10.dp),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭命令面板")
                }
            }
            HorizontalDivider()
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (items.isEmpty()) "这个 agent 还没有可用的斜杠命令" else "没有匹配的命令",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    if (common.isNotEmpty()) {
                        item(key = "common-header") { SectionHeader("常用") }
                        items(common, key = { "common-" + it.name }) { item ->
                            CommandRow(item = item, onClick = { onPick(item) })
                        }
                    }
                    if (rest.isNotEmpty()) {
                        item(key = "all-header") { SectionHeader("全部") }
                        items(rest, key = { "all-" + it.name }) { item ->
                            CommandRow(item = item, onClick = { onPick(item) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
private fun CommandRow(item: SlashCommandItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .background(
                            MaterialTheme.colorScheme.secondaryContainer,
                            RoundedCornerShape(6.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = item.command,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                    )
                }
                if (item.argumentHint.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.argumentHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (item.description.isNotBlank()) {
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // pin / unpin: one tap, no long-press (the panel closes under the thumb on this device)
        IconButton(onClick = { DualPrefs.toggleFavorite(item.name) }) {
            Icon(
                imageVector = if (DualPrefs.isFavorite(item.name)) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (DualPrefs.isFavorite(item.name)) "从常用移除" else "加入常用",
                tint = if (DualPrefs.isFavorite(item.name)) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
