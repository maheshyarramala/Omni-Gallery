package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.SemanticSearchEngine
import com.example.data.model.GalleryFilterState
import com.example.data.model.MediaItemUi
import com.example.data.model.MediaTypeFilter
import com.example.data.model.TagMatchMode
import com.example.ui.AiViewModel
import com.example.ui.GalleryViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MediaGridItem
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: GalleryViewModel,
    aiViewModel: AiViewModel,
    onBack: () -> Unit,
    onOpenMedia: (MediaItemUi, List<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val traditionalResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val allMedia by viewModel.allEnrichedMedia.collectAsStateWithLifecycle()
    val tags by viewModel.sortedTags.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val aiSettings by aiViewModel.aiSettings.collectAsStateWithLifecycle()
    val activeBackends by aiViewModel.activeBackends.collectAsStateWithLifecycle()
    val clipReady by aiViewModel.clipReady.collectAsStateWithLifecycle()
    val aiLabelsByMedia by aiViewModel.activeLabelsByMedia.collectAsStateWithLifecycle()
    val aiObjectsByMedia by aiViewModel.detectedObjectsByMedia.collectAsStateWithLifecycle()
    val aiEmbeddingsByMedia by aiViewModel.embeddingsByMedia.collectAsStateWithLifecycle()
    val aiOcrByMedia by aiViewModel.ocrByMedia.collectAsStateWithLifecycle()
    val objectSummaries by aiViewModel.objectSummaries.collectAsStateWithLifecycle()

    var smartAiMode by remember { mutableStateOf(true) }
    var queryVectorPair by remember { mutableStateOf<Pair<String, FloatArray>?>(null) }

    LaunchedEffect(searchFilter.searchQuery, clipReady, smartAiMode, aiSettings.smartSearchEnabled) {
        val q = searchFilter.searchQuery.trim()
        if (!smartAiMode || !aiSettings.smartSearchEnabled || !clipReady || q.length < 2) {
            queryVectorPair = null
            return@LaunchedEffect
        }
        delay(220)
        queryVectorPair = aiViewModel.computeTextQueryEmbedding(q)
    }

    val smartMatches = remember(
        searchFilter.searchQuery,
        allMedia,
        aiLabelsByMedia,
        aiObjectsByMedia,
        aiOcrByMedia,
        aiEmbeddingsByMedia,
        queryVectorPair,
        aiSettings.smartSearchEnabled,
        smartAiMode
    ) {
        if (!smartAiMode || !aiSettings.smartSearchEnabled || searchFilter.searchQuery.trim().length < 2) {
            emptyList()
        } else {
            SemanticSearchEngine.search(
                query = searchFilter.searchQuery,
                mediaItems = allMedia,
                labelsByMedia = aiLabelsByMedia,
                ocrByMedia = aiOcrByMedia,
                objectsByMedia = aiObjectsByMedia,
                queryVector = queryVectorPair?.second,
                queryModelId = queryVectorPair?.first,
                embeddingsByMedia = aiEmbeddingsByMedia
            )
        }
    }
    val smartReasonsById = remember(smartMatches) {
        smartMatches.associate { it.mediaId to it.reasons }
    }
    val results = remember(traditionalResults, smartMatches, allMedia, searchFilter.searchQuery, smartAiMode) {
        if (smartAiMode && smartMatches.isNotEmpty() && searchFilter.selectedTagIds.isEmpty() && !searchFilter.favoritesOnly) {
            val byId = allMedia.associateBy { it.id }
            val ranked = smartMatches.mapNotNull { byId[it.mediaId] }
            val seen = ranked.mapTo(HashSet()) { it.id }
            ranked + traditionalResults.filterNot { it.id in seen }
        } else {
            traditionalResults
        }
    }

    val orderedIds = remember(results) { results.map { it.id } }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Instant Tag Search", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (searchFilter.isActive) {
                    IconButton(onClick = { viewModel.updateSearchFilter { GalleryFilterState() } }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            }
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchFilter.searchQuery,
                onValueChange = { q -> viewModel.updateSearchFilter { it.copy(searchQuery = q) } },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchFilter.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchFilter { it.copy(searchQuery = "") } }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear text")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("instant_search_input")
            )

            // Match mode AND / OR + Media type + Favorites
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                SingleChoiceSegmentedButtonRow {
                    TagMatchMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = searchFilter.tagMatchMode == mode,
                            onClick = { viewModel.setTagMatchMode(mode, forSearch = true) },
                            shape = SegmentedButtonDefaults.itemShape(idx, 2),
                            modifier = Modifier.testTag("search_mode_${mode.name.lowercase()}")
                        ) {
                            Text(mode.name)
                        }
                    }
                }
                Spacer(Modifier.width(4.dp))
                MediaTypeFilter.entries.forEach { type ->
                    FilterChip(
                        selected = searchFilter.mediaType == type,
                        onClick = { viewModel.updateSearchFilter { it.copy(mediaType = type) } },
                        label = { Text(type.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
                FilterChip(
                    selected = searchFilter.favoritesOnly,
                    onClick = { viewModel.updateSearchFilter { it.copy(favoritesOnly = !it.favoritesOnly) } },
                    label = { Text("Favorites") },
                    leadingIcon = { Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                if (aiSettings.smartSearchEnabled) {
                    FilterChip(
                        selected = smartAiMode,
                        onClick = { smartAiMode = !smartAiMode },
                        label = { Text("Smart AI") },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("search_smart_ai_chip")
                    )
                }
            }

            // Honest active search mode subtitle
            if (aiSettings.smartSearchEnabled && smartAiMode) {
                Text(
                    text = "Offline mode: ${activeBackends.smartSearchBackend}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Suggested Smart AI queries + detected object chips
            if (aiSettings.smartSearchEnabled && smartAiMode && searchFilter.searchQuery.isBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    objectSummaries.take(6).forEach { obj ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.updateSearchFilter { it.copy(searchQuery = obj.label) }
                            },
                            label = { Text("Obj: ${obj.label} (${obj.itemCount})") }
                        )
                    }
                    SemanticSearchEngine.SUGGESTED_QUERIES.forEach { suggestion ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.updateSearchFilter { it.copy(searchQuery = suggestion) }
                            },
                            label = { Text(suggestion.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }

            // Selectable Smart Tag chips
            if (tags.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    tags.forEach { tag ->
                        val selected = tag.tagId in searchFilter.selectedTagIds
                        val color = parseHexColor(tag.colorHex)
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.toggleSearchTag(tag.tagId) },
                            label = { Text("${tag.name} (${tag.itemCount})") },
                            leadingIcon = {
                                if (selected) {
                                    Icon(Icons.Filled.Label, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = color.copy(alpha = 0.22f),
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.testTag("search_tag_chip_${tag.tagId}")
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            ) {
                Text(
                    text = "${results.size} matching item${if (results.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (searchFilter.tagMatchMode == TagMatchMode.AND) "Matching ALL terms" else "Matching ANY term",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (results.isEmpty()) {
            EmptyStateView(
                icon = Icons.Outlined.SearchOff,
                title = "No matching photos or videos",
                subtitle = "Try typing a tag, detected object, OCR text (EN/HI/TE), or clearing active filters."
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(settings.gridColumns),
                contentPadding = PaddingValues(4.dp, 6.dp, 4.dp, 16.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("search_results_grid")
            ) {
                items(results, key = { it.id }) { item ->
                    val reasons = smartReasonsById[item.id]
                    Box {
                        MediaGridItem(
                            item = item,
                            isSelected = false,
                            selectionMode = false,
                            onClick = { onOpenMedia(item, orderedIds) },
                            onLongClick = {}
                        )
                        if (!reasons.isNullOrEmpty() && smartAiMode) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                                shape = RoundedCornerShape(topStart = 8.dp),
                                modifier = Modifier.align(Alignment.BottomEnd)
                            ) {
                                Text(
                                    text = reasons.first(),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
