package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.TagEntity
import com.example.data.db.TagWithCount
import com.example.data.model.TagPalette
import com.example.ui.theme.parseHexColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TagAssignBottomSheet(
    title: String,
    subtitle: String? = null,
    allTags: List<TagWithCount>,
    recentTags: List<TagEntity>,
    initiallySelectedTagIds: Set<Long>,
    showRemoveOption: Boolean = false,
    onCreateTag: (name: String, colorHex: String, description: String, onCreated: (TagEntity) -> Unit) -> Unit,
    onApplyAssign: (Set<Long>) -> Unit,
    onApplyRemove: ((Set<Long>) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var search by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(TagPalette.Colors.first()) }
    var newTagDescription by remember { mutableStateOf("") }
    var showColorRow by remember { mutableStateOf(false) }

    val selectedIds = remember(initiallySelectedTagIds) {
        mutableStateListOf<Long>().apply { addAll(initiallySelectedTagIds) }
    }

    val filteredTags = remember(allTags, search) {
        if (search.isBlank()) allTags
        else allTags.filter { it.name.contains(search.trim(), ignoreCase = true) }
    }

    val exactMatchExists = remember(allTags, search) {
        val clean = search.trim().lowercase()
        clean.isEmpty() || allTags.any { it.normalizedName == clean }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = {
                    search = it
                    if (it.isNotBlank() && !allTags.any { t -> t.normalizedName == it.trim().lowercase() }) {
                        showColorRow = true
                    }
                },
                placeholder = { Text("Search or type new tag name…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tag_sheet_search_input")
            )

            // Quick inline tag creation when typed name doesn't exist
            if (!exactMatchExists) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(selectedColor))
                        )
                        Text(
                            text = "Create \"${search.trim()}\"",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val name = search.trim()
                                onCreateTag(name, selectedColor, newTagDescription) { created ->
                                    if (!selectedIds.contains(created.tagId)) {
                                        selectedIds.add(created.tagId)
                                    }
                                    search = ""
                                    newTagDescription = ""
                                    showColorRow = false
                                }
                            },
                            modifier = Modifier.testTag("tag_sheet_create_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Create")
                        }
                    }

                    if (showColorRow) {
                        TagColorPickerRow(
                            selectedHex = selectedColor,
                            onSelect = { selectedColor = it }
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Recently used tags shortcut row
                if (search.isBlank() && recentTags.isNotEmpty()) {
                    Text(
                        text = "Recently Used",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        recentTags.take(8).forEach { tag ->
                            val isSelected = tag.tagId in selectedIds
                            val tagColor = parseHexColor(tag.colorHex)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) selectedIds.remove(tag.tagId) else selectedIds.add(tag.tagId)
                                },
                                label = { Text(tag.name) },
                                leadingIcon = {
                                    if (isSelected) {
                                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(tagColor)
                                        )
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tagColor.copy(alpha = 0.22f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                    HorizontalDivider()
                }

                Text(
                    text = if (search.isBlank()) "All Tags (${allTags.size})" else "Matching Tags (${filteredTags.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (filteredTags.isEmpty()) {
                    Text(
                        text = "No matching tags yet. Type a name above to create one!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filteredTags.forEach { tag ->
                            val isSelected = tag.tagId in selectedIds
                            val tagColor = parseHexColor(tag.colorHex)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) selectedIds.remove(tag.tagId) else selectedIds.add(tag.tagId)
                                },
                                label = { Text("${tag.name} (${tag.itemCount})") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Filled.Check else Icons.Filled.Label,
                                        contentDescription = null,
                                        tint = if (isSelected) tagColor else tagColor.copy(alpha = 0.85f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tagColor.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.testTag("tag_chip_select_${tag.tagId}")
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (showRemoveOption && onApplyRemove != null) {
                    OutlinedButton(
                        onClick = {
                            onApplyRemove(selectedIds.toSet())
                            onDismiss()
                        },
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("tag_sheet_remove_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Remove Selected", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancel", maxLines = 1)
                    }
                }
                Button(
                    onClick = {
                        onApplyAssign(selectedIds.toSet())
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tag_sheet_apply_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (showRemoveOption) "Add Tags" else "Save Tags",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun TagColorPickerRow(
    selectedHex: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        TagPalette.Colors.take(8).forEach { hex ->
            val color = parseHexColor(hex)
            val isSelected = hex.equals(selectedHex, ignoreCase = true)
            val checkInk = if (color.luminance() > 0.52f) Color(0xFF111116) else Color.White
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (isSelected) 2.5.dp else 0.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) }
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected color",
                        tint = checkInk,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
