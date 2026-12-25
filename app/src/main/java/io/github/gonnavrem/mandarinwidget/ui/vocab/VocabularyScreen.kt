package io.github.gonnavrem.mandarinwidget.ui.vocab

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.data.repository.ListStructure
import io.github.gonnavrem.mandarinwidget.data.repository.MandarinRepository
import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.ui.detail.WordDetailActivity
import io.github.gonnavrem.mandarinwidget.ui.detail.WordDetailSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class VocabListCardModel(
    val list: VocabList,
    val structure: ListStructure,
    val summary: ListProgressSummary
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabularyScreen(
    repository: MandarinRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsState()
    val settings by repository.settings.collectAsState()
    val progressMap by repository.observeProgress().collectAsState(initial = emptyMap())

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(VocabStatusFilter.ALL) }

    var listCards by remember { mutableStateOf<List<VocabListCardModel>>(emptyList()) }
    var searchResults by remember { mutableStateOf<List<VocabWord>>(emptyList()) }

    var activeListId by remember { mutableStateOf<String?>(null) }
    var activeListWords by remember { mutableStateOf<List<VocabWord>>(emptyList()) }
    var activeDetailWord by remember { mutableStateOf<VocabWord?>(null) }
    var activeDetailTags by remember { mutableStateOf<List<String>>(emptyList()) }

    var showCreateListDialog by remember { mutableStateOf(false) }
    var renameTargetList by remember { mutableStateOf<VocabList?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importTargetListId by remember { mutableStateOf<String?>(null) }
    var wordEditorState by remember { mutableStateOf<Pair<String, VocabWord?>?>(null) }

    // Refresh list summaries when dataVersion or progress changes
    LaunchedEffect(dataVersion, progressMap) {
        withContext(Dispatchers.IO) {
            repository.ensureSeededBlocking()
            val allLists = repository.getAllLists()
            val now = System.currentTimeMillis()
            val models = allLists.map { list ->
                val structure = repository.getListStructure(list.id)
                val words = repository.getWordsForList(list.id)
                val summary = VocabLogic.computeListProgress(words, progressMap, now)
                VocabListCardModel(list = list, structure = structure, summary = summary)
            }
            listCards = models
            activeListId?.let { id ->
                activeListWords = repository.getWordsForList(id)
            }
        }
    }

    // Global search / status filter results
    val isGlobalFiltered = searchQuery.isNotBlank() || statusFilter != VocabStatusFilter.ALL
    LaunchedEffect(searchQuery, statusFilter, dataVersion, progressMap) {
        if (!isGlobalFiltered) {
            searchResults = emptyList()
            return@LaunchedEffect
        }
        searchResults = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val candidates = if (searchQuery.isNotBlank()) {
                repository.searchWords(searchQuery, listId = null, limit = 250)
            } else {
                // Collect words matching status filter across all lists
                val matchedSimplified = progressMap.values
                    .filter { p ->
                        when (statusFilter) {
                            VocabStatusFilter.ALL -> true
                            VocabStatusFilter.ON_COOLDOWN ->
                                io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine.isOnCooldown(p, now)
                            VocabStatusFilter.MASTERED -> p.isMastered
                            VocabStatusFilter.FAVORITES -> p.isFavorite
                        }
                    }
                    .map { it.simplified }
                matchedSimplified.mapNotNull { simp -> repository.findWordsByHanzi(simp).firstOrNull() }
            }
            val deduped = LinkedHashMap<String, VocabWord>()
            for (w in candidates) {
                deduped.putIfAbsent(w.simplified, w)
            }
            VocabLogic.filterWords(deduped.values.toList(), progressMap, statusFilter, now)
        }
    }

    fun openWordDetail(word: VocabWord) {
        scope.launch {
            val matches = withContext(Dispatchers.IO) { repository.findWordsByHanzi(word.simplified) }
            activeDetailTags = WordDetailActivity.buildWordTags(word, matches)
            activeDetailWord = word
        }
    }

    val builtinCards = remember(listCards) { listCards.filter { it.list.isBuiltin } }
    val customCards = remember(listCards) { listCards.filter { !it.list.isBuiltin } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.vocab_title)) },
                actions = {
                    IconButton(
                        onClick = {
                            importTargetListId = null
                            showImportDialog = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileUpload,
                            contentDescription = stringResource(R.string.vocab_import_title)
                        )
                    }
                    IconButton(onClick = { showCreateListDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.vocab_new_list_title)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Global Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.vocab_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.vocab_clear_search))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Global Status Filter Chips
            StatusFilterRow(
                selected = statusFilter,
                onSelect = { statusFilter = it }
            )

            if (isGlobalFiltered) {
                if (searchResults.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.vocab_no_search_results),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(searchResults, key = { it.id }) { word ->
                            WordListRow(
                                word = word,
                                progress = progressMap[word.simplified],
                                editable = false,
                                onClick = { openWordDetail(word) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Built-in HSK Datasets
                    item(key = "header_hsk") {
                        Text(
                            text = stringResource(R.string.vocab_section_hsk),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    items(builtinCards, key = { it.list.id }) { model ->
                        VocabListCard(
                            model = model,
                            onClick = { activeListId = model.list.id }
                        )
                    }

                    // Custom Lists
                    item(key = "header_custom") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.vocab_section_custom),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = {
                                    importTargetListId = null
                                    showImportDialog = true
                                }
                            ) {
                                Text(stringResource(R.string.vocab_import_title))
                            }
                        }
                    }

                    if (customCards.isEmpty()) {
                        item(key = "custom_empty") {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.vocab_custom_empty_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(R.string.vocab_custom_empty_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = {
                                                importTargetListId = null
                                                showImportDialog = true
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FileUpload,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.vocab_import_title))
                                        }
                                        OutlinedButton(onClick = { showCreateListDialog = true }) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.vocab_new_list_title))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(customCards, key = { it.list.id }) { model ->
                            VocabListCard(
                                model = model,
                                onClick = { activeListId = model.list.id }
                            )
                        }
                    }
                }
            }
        }
    }

    // List Detail Sheet
    val activeCard = listCards.firstOrNull { it.list.id == activeListId }
    if (activeCard != null) {
        ListDetailSheet(
            list = activeCard.list,
            structure = activeCard.structure,
            allWords = activeListWords,
            progressMap = progressMap,
            onWordClick = { word -> openWordDetail(word) },
            onAddWord = { wordEditorState = activeCard.list.id to null },
            onEditWord = { word -> wordEditorState = activeCard.list.id to word },
            onDeleteWord = { word ->
                scope.launch(Dispatchers.IO) {
                    repository.deleteWord(word.id)
                }
            },
            onImportIntoList = {
                importTargetListId = activeCard.list.id
                showImportDialog = true
            },
            onRenameList = { renameTargetList = activeCard.list },
            onDeleteList = {
                val idToDelete = activeCard.list.id
                activeListId = null
                scope.launch(Dispatchers.IO) {
                    repository.deleteCustomList(idToDelete)
                }
            },
            onDismiss = { activeListId = null }
        )
    }

    // Word Detail Sheet
    val detailWord = activeDetailWord
    if (detailWord != null) {
        WordDetailSheet(
            word = detailWord,
            progress = progressMap[detailWord.simplified],
            tags = activeDetailTags,
            settings = settings,
            onToggleFavorite = {
                scope.launch(Dispatchers.IO) { repository.toggleFavorite(detailWord.simplified) }
            },
            onMarkKnown = {
                scope.launch(Dispatchers.IO) { repository.markWordKnown(detailWord.simplified) }
            },
            onResetSrs = {
                scope.launch(Dispatchers.IO) { repository.resetWordProgress(detailWord.simplified) }
            },
            onDismiss = { activeDetailWord = null }
        )
    }

    // Create Custom List Dialog
    if (showCreateListDialog) {
        ListMetadataDialog(
            title = stringResource(R.string.vocab_new_list_title),
            initialName = "",
            initialDescription = "",
            onConfirm = { name, desc ->
                showCreateListDialog = false
                scope.launch {
                    val created = withContext(Dispatchers.IO) {
                        repository.createCustomList(name, desc)
                    }
                    activeListId = created.id
                }
            },
            onDismiss = { showCreateListDialog = false }
        )
    }

    // Rename Custom List Dialog
    val renameTarget = renameTargetList
    if (renameTarget != null) {
        ListMetadataDialog(
            title = stringResource(R.string.vocab_rename_list),
            initialName = renameTarget.name,
            initialDescription = renameTarget.description,
            onConfirm = { name, desc ->
                renameTargetList = null
                scope.launch(Dispatchers.IO) {
                    repository.updateCustomList(renameTarget.id, name, desc)
                }
            },
            onDismiss = { renameTargetList = null }
        )
    }

    // Word Editor Dialog
    val editorPair = wordEditorState
    if (editorPair != null) {
        val (targetListId, editingWord) = editorPair
        val existingLevels = remember(listCards, targetListId) {
            listCards.firstOrNull { it.list.id == targetListId }?.structure?.namedLevels.orEmpty()
        }
        WordEditorDialog(
            listId = targetListId,
            initialWord = editingWord,
            existingLevels = existingLevels,
            onLookupHanzi = { hanzi -> repository.lookupDictionaryEntry(hanzi) },
            onSave = { updatedWord ->
                wordEditorState = null
                scope.launch(Dispatchers.IO) {
                    if (updatedWord.id == 0L) {
                        repository.insertWord(updatedWord)
                    } else {
                        repository.updateWord(updatedWord)
                    }
                }
            },
            onDismiss = { wordEditorState = null }
        )
    }

    // Smart Import Dialog
    if (showImportDialog) {
        ImportDialog(
            customLists = customCards.map { it.list },
            initialTargetListId = importTargetListId,
            onLookupHanzi = { hanzi -> repository.lookupDictionaryEntry(hanzi) },
            onConfirmImport = { targetListId, newName, newDesc, preview ->
                showImportDialog = false
                scope.launch {
                    val destId = withContext(Dispatchers.IO) {
                        val listId = targetListId ?: repository.createCustomList(newName, newDesc).id
                        repository.insertWords(preview.toVocabWords(listId))
                        listId
                    }
                    Toast.makeText(
                        context,
                        resources.getString(R.string.vocab_import_success, preview.entries.size),
                        Toast.LENGTH_SHORT
                    ).show()
                    activeListId = destId
                }
            },
            onDismiss = { showImportDialog = false }
        )
    }
}

@Composable
internal fun VocabListCard(
    model: VocabListCardModel,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.LibraryBooks,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = model.list.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = stringResource(R.string.studio_list_word_count, model.summary.totalWords),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (model.list.description.isNotBlank()) {
                Text(
                    text = model.list.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!model.structure.isFlat && model.structure.namedLevels.isNotEmpty()) {
                Text(
                    text = model.structure.namedLevels.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            LinearProgressIndicator(
                progress = { model.summary.progressFraction },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(
                        R.string.vocab_list_mastery_summary,
                        model.summary.masteredCount,
                        model.summary.totalWords
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (model.summary.onCooldownCount > 0) {
                    Text(
                        text = stringResource(R.string.vocab_cooldown_count, model.summary.onCooldownCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ListMetadataDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.vocab_list_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.vocab_list_desc_optional)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = { onConfirm(name.trim(), description.trim()) }
            ) {
                Text(stringResource(R.string.studio_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.studio_cancel))
            }
        }
    )
}
