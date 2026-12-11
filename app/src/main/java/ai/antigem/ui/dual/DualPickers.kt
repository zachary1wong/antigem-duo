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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilterChip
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
import ai.antigem.domain.model.AiModel
import ai.antigem.domain.model.ThinkingLevel
import ai.antigem.domain.model.ThinkingPreference

/**
 * Duo: the workbench's own pickers.
 *
 * The upstream selectors are ModalBottomSheets, and a bottom sheet is a Dialog - a window of its own. On the lower
 * screen that window has no Activity token to attach to (the display is a Presentation), so Android refuses it:
 * "token null is not valid". These are plain surfaces inside the workbench composition instead: same theme, same
 * screen, no second window, nothing to crash.
 */
@Composable
fun DualModelPicker(
    models: List<AiModel>,
    selectedId: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenProviders: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val visible = remember(models, query) {
        if (query.isBlank()) models
        else models.filter { it.displayName.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true) }
    }

    DualPanel(title = "模型", onDismiss = onDismiss, modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            singleLine = true,
            placeholder = { Text("搜索模型", style = MaterialTheme.typography.bodySmall) },
            shape = RoundedCornerShape(10.dp),
        )
        if (models.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "还没有可用的模型",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.padding(6.dp))
                    TextButton(onClick = onOpenProviders) { Text("打开 Provider 设置") }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(visible, key = { it.id }) { model ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(model.id) }
                            .background(
                                if (model.id == selectedId) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.background
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                model.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                model.id,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (model.id == selectedId) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "当前模型",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DualThinkingPicker(
    preference: ThinkingPreference,
    onPick: (ThinkingPreference) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DualPanel(title = "推理强度", onDismiss = onDismiss, modifier = modifier) {
        LazyColumn(Modifier.fillMaxSize()) {
            items(ThinkingLevel.entries.toList(), key = { it.name }) { level ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(preference.copy(level = level)) }
                        .background(
                            if (level == preference.level) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.background
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(level.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            level.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (level == preference.level) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "当前档位",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            item(key = "custom-tokens") {
                // the custom level's budget: a few presets rather than a text field (a handheld keyboard in a panel)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("自定义", style = MaterialTheme.typography.labelMedium)
                    listOf(4096, 8192, 16384, 32768).forEach { tokens ->
                        FilterChip(
                            selected = preference.level == ThinkingLevel.CUSTOM && preference.customTokens == tokens,
                            onClick = { onPick(ThinkingPreference(ThinkingLevel.CUSTOM, tokens)) },
                            label = { Text("${tokens / 1024}K", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.heightIn(min = 32.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DualPanel(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭")
                }
            }
            HorizontalDivider()
            content()
        }
    }
}
