package io.github.gonnavrem.mandarinwidget.ui.vocab

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.data.repository.ListStructure
import io.github.gonnavrem.mandarinwidget.domain.importexport.VocabExporter
import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine
import java.io.IOException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListDetailSheet(
    list: VocabList,
    structure: ListStructure,
    allWords: List<VocabWord>,
    progressMap: Map<String, WordProgress>,
    onWordClick: (VocabWord) -> Unit,
    onAddWord: () -> Unit,
    onEditWord: (VocabWord) -> Unit,
    onDeleteWord: (VocabWord) -> Unit,
    onImportIntoList: () -> Unit,
    onRenameList: () -> Unit,
    onDeleteList: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedLevel by remember(list.id) { mutableStateOf<String?>(null) }
    var searchQuery by remember(list.id) { mutableStateOf("") }
    var statusFilter by remember(list.id) { mutableStateOf(VocabStatusFilter.ALL) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val summary = remember(allWords, progressMap) {
        VocabLogic.computeListProgress(allWords, progressMap, now)
    }

    val filteredWords = remember(allWords, selectedLevel, searchQuery, statusFilter, progressMap) {
        val byLevel = if (selectedLevel == null) {
            allWords
        } else {
            allWords.filter { it.level == selectedLevel }
        }
        val byStatus = VocabLogic.filterWords(byLevel, progressMap, statusFilter, now)
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            byStatus
        } else {
            byStatus.filter { w ->
                w.simplified.contains(q, ignoreCase = true) ||
                    w.traditional.contains(q, ignoreCase = true) ||
                    w.pinyin.contains(q, ignoreCase = true) ||
                    w.pinyinNumeric.contains(q, ignoreCase = true) ||
                    w.primaryMeaning.contains(q, ignoreCase = true) ||
                    w.meanings.any { it.contains(q, ignoreCase = true) }
            }
        }
    }

    val exportSuccessText = stringResource(R.string.vocab_export_success)
    val exportErrorText = stringResource(R.string.vocab_export_error)

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val content = VocabExporter.exportToJson(list, allWords)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(context, exportSuccessText, Toast.LENGTH_SHORT).show()
        } catch (_: IOException) {
            Toast.makeText(context, exportErrorText, Toast.LENGTH_SHORT).show()
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val content = VocabExporter.exportToCsv(allWords)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(context, exportSuccessText, Toast.LENGTH_SHORT).show()
        } catch (_: IOException) {
            Toast.makeText(context, exportErrorText, Toast.LENGTH_SHORT).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = list.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (list.description.isNotBlank()) {
                        Text(
                            text = list.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!list.isBuiltin) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onAddWord) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.vocab_add_word_title)
                            )
                        }
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.vocab_list_actions_cd)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.vocab_import_title)) },
                                leadingIcon = { Icon(Icons.Filled.FileUpload, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onImportIntoList()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.vocab_export_json)) },
                                leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    val safeName = list.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                    exportJsonLauncher.launch("${safeName}.json")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.vocab_export_csv)) },
                                leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    val safeName = list.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                    exportCsvLauncher.launch("${safeName}.csv")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.vocab_rename_list)) },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onRenameList()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.vocab_delete_list),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    showDeleteConfirm = true
                                }
                            )
                        }
                    }
                }
            }

            // Mastery Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(
                            R.string.vocab_list_mastery_summary,
                            summary.masteredCount,
                            summary.totalWords
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (summary.onCooldownCount > 0) {
                        Text(
                            text = stringResource(R.string.vocab_cooldown_count, summary.onCooldownCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { summary.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Level filter chips (only for leveled or mixed lists — never synthetic sub-levels for flat lists)
            if (!structure.isFlat && structure.namedLevels.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedLevel == null,
                        onClick = { selectedLevel = null },
                        label = { Text(stringResource(R.string.vocab_filter_all)) }
                    )
                    structure.namedLevels.forEach { lvl ->
                        val count = structure.levelCounts[lvl] ?: 0
                        FilterChip(
                            selected = selectedLevel == lvl,
                            onClick = { selectedLevel = if (selectedLevel == lvl) null else lvl },
                            label = { Text(stringResource(R.string.studio_level_chip_label, lvl, count)) }
                        )
                    }
                    if (structure.hasUnleveled) {
                        val count = structure.levelCounts[""] ?: 0
                        FilterChip(
                            selected = selectedLevel == "",
                            onClick = { selectedLevel = if (selectedLevel == "") null else "" },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.studio_level_chip_label,
                                        stringResource(R.string.studio_level_unleveled),
                                        count
                                    )
                                )
                            }
                        )
                    }
                }
            }

            // Search & Status Filter
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.vocab_search_in_list_hint)) },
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

            StatusFilterRow(
                selected = statusFilter,
                onSelect = { statusFilter = it }
            )

            HorizontalDivider()

            // Word list
            if (filteredWords.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.vocab_empty_words),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!list.isBuiltin && allWords.isEmpty()) {
                        TextButton(onClick = onAddWord) {
                            Text(stringResource(R.string.vocab_add_word_title))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filteredWords, key = { it.id }) { word ->
                        WordListRow(
                            word = word,
                            progress = progressMap[word.simplified],
                            editable = !list.isBuiltin,
                            onClick = { onWordClick(word) },
                            onEdit = { onEditWord(word) },
                            onDelete = { onDeleteWord(word) }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.vocab_delete_list_confirm_title)) },
            text = { Text(stringResource(R.string.vocab_delete_list_confirm_body, list.name)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteList()
                    }
                ) {
                    Text(stringResource(R.string.studio_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.studio_cancel))
                }
            }
        )
    }
}

@Composable
internal fun StatusFilterRow(
    selected: VocabStatusFilter,
    onSelect: (VocabStatusFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val items = listOf(
            VocabStatusFilter.ALL to R.string.vocab_filter_all,
            VocabStatusFilter.ON_COOLDOWN to R.string.vocab_filter_cooldown,
            VocabStatusFilter.MASTERED to R.string.vocab_filter_mastered,
            VocabStatusFilter.FAVORITES to R.string.vocab_filter_favorites
        )
        items.forEach { (filter, labelRes) ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = { Text(stringResource(labelRes)) }
            )
        }
    }
}

@Composable
internal fun WordListRow(
    word: VocabWord,
    progress: WordProgress?,
    editable: Boolean,
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val now = System.currentTimeMillis()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = word.simplified,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (word.pinyin.isNotBlank()) {
                    Text(
                        text = word.pinyin,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (word.level.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = word.level,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (word.primaryMeaning.isNotBlank()) {
                Text(
                    text = word.primaryMeaning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Status indicators
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (progress?.isFavorite == true) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
            }
            when {
                progress?.isMastered == true -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = stringResource(R.string.vocab_badge_mastered),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                SrsEngine.isOnCooldown(progress, now) -> {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = stringResource(R.string.vocab_badge_cooldown),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (editable && onEdit != null && onDelete != null) {
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.vocab_edit_word_title),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.studio_delete),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
