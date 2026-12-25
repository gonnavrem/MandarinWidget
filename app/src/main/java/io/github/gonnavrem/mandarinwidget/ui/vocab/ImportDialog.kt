package io.github.gonnavrem.mandarinwidget.ui.vocab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.domain.importexport.ImportFormat
import io.github.gonnavrem.mandarinwidget.domain.importexport.ImportPreviewResult
import io.github.gonnavrem.mandarinwidget.domain.importexport.SmartVocabImporter
import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import java.io.IOException

private const val EXAMPLE_HANZI_ONLY = "机场\n护照\n酒店"
private const val EXAMPLE_CSV = "hanzi,pinyin,meaning,level\n机场,jīchǎng,airport,Travel\n护照,hùzhào,passport,Travel"
private const val EXAMPLE_PLECO = "// Transport\n机场[機場]\tji1chang3\tairport\n火车站[火車站]\thuo3che1zhan4\ttrain station"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportDialog(
    customLists: List<VocabList>,
    initialTargetListId: String? = null,
    onLookupHanzi: (String) -> VocabWord?,
    onConfirmImport: (
        targetListId: String?,
        newListName: String,
        newListDescription: String,
        preview: ImportPreviewResult
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var rawText by remember { mutableStateOf("") }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var showFormatsHelp by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImportPreviewResult?>(null) }
    var selectedTargetListId by remember(initialTargetListId) { mutableStateOf(initialTargetListId) }
    var newListName by remember { mutableStateOf("") }
    var newListDescription by remember { mutableStateOf("") }
    var readError by remember { mutableStateOf<String?>(null) }

    fun runPreview(input: String, fallbackName: String? = null) {
        val result = SmartVocabImporter.parse(input, lookupByHanzi = onLookupHanzi)
        preview = result
        if (selectedTargetListId == null && newListName.isBlank()) {
            newListName = result.suggestedName
                ?: fallbackName?.substringBeforeLast('.')
                ?: ""
        }
        if (selectedTargetListId == null && newListDescription.isBlank() && !result.suggestedDescription.isNullOrBlank()) {
            newListDescription = result.suggestedDescription
        }
    }

    val fileReadErrorText = stringResource(R.string.vocab_import_file_error)
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val fileName = queryDisplayName(context, uri)
            val content = context.contentResolver.openInputStream(uri)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            selectedFileName = fileName
            rawText = content
            readError = null
            runPreview(content, fallbackName = fileName)
        } catch (e: IOException) {
            readError = e.localizedMessage ?: fileReadErrorText
        }
    }

    val currentPreview = preview
    val canConfirm = currentPreview != null &&
        currentPreview.entries.isNotEmpty() &&
        (selectedTargetListId != null || newListName.trim().isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vocab_import_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // File picker button
                OutlinedButton(
                    onClick = {
                        openDocumentLauncher.launch(arrayOf("text/*", "application/json", "*/*"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Filled.FileOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = selectedFileName
                            ?: stringResource(R.string.vocab_import_pick_file)
                    )
                }

                if (readError != null) {
                    Text(
                        text = readError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Paste text input
                OutlinedTextField(
                    value = rawText,
                    onValueChange = {
                        rawText = it
                        preview = null
                    },
                    label = { Text(stringResource(R.string.vocab_import_paste_label)) },
                    placeholder = { Text(stringResource(R.string.vocab_import_paste_hint)) },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth()
                )

                // Analyze / Preview button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showFormatsHelp = !showFormatsHelp }) {
                        Text(stringResource(R.string.vocab_import_formats_toggle))
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showFormatsHelp) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    OutlinedButton(
                        enabled = rawText.isNotBlank(),
                        onClick = { runPreview(rawText, fallbackName = selectedFileName) }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Preview,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.vocab_import_preview_btn))
                    }
                }

                // Collapsible Accepted Formats & Copyable Snippets
                if (showFormatsHelp) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.vocab_import_formats_desc),
                                style = MaterialTheme.typography.bodySmall
                            )
                            ExampleSnippetRow(
                                label = stringResource(R.string.vocab_import_example_hanzi),
                                snippet = EXAMPLE_HANZI_ONLY,
                                onUseSnippet = {
                                    rawText = EXAMPLE_HANZI_ONLY
                                    runPreview(EXAMPLE_HANZI_ONLY)
                                }
                            )
                            ExampleSnippetRow(
                                label = stringResource(R.string.vocab_import_example_csv),
                                snippet = EXAMPLE_CSV,
                                onUseSnippet = {
                                    rawText = EXAMPLE_CSV
                                    runPreview(EXAMPLE_CSV)
                                }
                            )
                            ExampleSnippetRow(
                                label = stringResource(R.string.vocab_import_example_pleco),
                                snippet = EXAMPLE_PLECO,
                                onUseSnippet = {
                                    rawText = EXAMPLE_PLECO
                                    runPreview(EXAMPLE_PLECO)
                                }
                            )
                        }
                    }
                }

                // Structured Preview Summary
                if (currentPreview != null) {
                    HorizontalDivider()
                    ImportPreviewCard(preview = currentPreview)

                    // Target list selector
                    Text(
                        text = stringResource(R.string.vocab_import_destination),
                        style = MaterialTheme.typography.labelLarge
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedTargetListId == null,
                            onClick = { selectedTargetListId = null },
                            label = { Text(stringResource(R.string.vocab_import_new_list)) }
                        )
                        customLists.forEach { list ->
                            FilterChip(
                                selected = selectedTargetListId == list.id,
                                onClick = { selectedTargetListId = list.id },
                                label = { Text(list.name) }
                            )
                        }
                    }

                    if (selectedTargetListId == null) {
                        OutlinedTextField(
                            value = newListName,
                            onValueChange = { newListName = it },
                            label = { Text(stringResource(R.string.vocab_list_name_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newListDescription,
                            onValueChange = { newListDescription = it },
                            label = { Text(stringResource(R.string.vocab_list_desc_optional)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canConfirm,
                onClick = {
                    val p = currentPreview ?: return@Button
                    onConfirmImport(
                        selectedTargetListId,
                        newListName.trim(),
                        newListDescription.trim(),
                        p
                    )
                }
            ) {
                Text(stringResource(R.string.vocab_import_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.studio_cancel))
            }
        }
    )
}

@Composable
private fun ExampleSnippetRow(
    label: String,
    snippet: String,
    onUseSnippet: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val exampleCopiedText = stringResource(R.string.vocab_import_example_copied)
                    TextButton(onClick = onUseSnippet) {
                        Text(stringResource(R.string.vocab_import_try_example))
                    }
                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText(label, snippet))
                            Toast.makeText(
                                context,
                                exampleCopiedText,
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = stringResource(R.string.detail_cd_copy),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Text(
                text = snippet,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportPreviewCard(preview: ImportPreviewResult) {
    val formatLabel = when (preview.detectedFormat) {
        ImportFormat.CANONICAL_JSON -> stringResource(R.string.vocab_format_canonical_json)
        ImportFormat.GENERIC_JSON -> stringResource(R.string.vocab_format_generic_json)
        ImportFormat.PLECO -> stringResource(R.string.vocab_format_pleco)
        ImportFormat.CSV -> stringResource(R.string.vocab_format_csv)
        ImportFormat.TSV -> stringResource(R.string.vocab_format_tsv)
        ImportFormat.DELIMITED -> stringResource(R.string.vocab_format_delimited)
        ImportFormat.PLAIN_TEXT -> stringResource(R.string.vocab_format_plain_text)
        ImportFormat.UNKNOWN -> stringResource(R.string.vocab_format_unknown)
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.vocab_import_detected_format, formatLabel),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = stringResource(
                    R.string.vocab_import_stats,
                    preview.entries.size,
                    preview.enrichedCount,
                    preview.skippedLines.size
                ),
                style = MaterialTheme.typography.bodySmall
            )

            if (preview.detectedLevels.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    preview.detectedLevels.take(8).forEach { lvl ->
                        AssistChip(
                            onClick = {},
                            enabled = false,
                            label = { Text(lvl) }
                        )
                    }
                }
            }

            if (preview.entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.vocab_import_no_entries),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                preview.entries.take(4).forEach { entry ->
                    val summaryLine = buildString {
                        append(entry.simplified)
                        if (entry.pinyin.isNotBlank()) append(" · ").append(entry.pinyin)
                        if (entry.primaryMeaning.isNotBlank()) append(" — ").append(entry.primaryMeaning)
                    }
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1
                    )
                }
                if (preview.entries.size > 4) {
                    Text(
                        text = stringResource(R.string.vocab_import_more_count, preview.entries.size - 4),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
}
