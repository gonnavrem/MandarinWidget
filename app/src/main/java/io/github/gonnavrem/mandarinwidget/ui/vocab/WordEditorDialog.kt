package io.github.gonnavrem.mandarinwidget.ui.vocab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.pinyin.PinyinUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordEditorDialog(
    listId: String,
    initialWord: VocabWord?,
    existingLevels: List<String>,
    onLookupHanzi: (String) -> VocabWord?,
    onSave: (VocabWord) -> Unit,
    onDismiss: () -> Unit
) {
    var simplified by remember(initialWord) { mutableStateOf(initialWord?.simplified.orEmpty()) }
    var traditional by remember(initialWord) {
        val initTrad = initialWord?.traditional.orEmpty()
        mutableStateOf(if (initTrad == initialWord?.simplified) "" else initTrad)
    }
    var pinyin by remember(initialWord) { mutableStateOf(initialWord?.pinyin.orEmpty()) }
    var meaning by remember(initialWord) {
        mutableStateOf(
            initialWord?.primaryMeaning?.ifBlank { initialWord.meanings.firstOrNull().orEmpty() }.orEmpty()
        )
    }
    var level by remember(initialWord) { mutableStateOf(initialWord?.level.orEmpty()) }
    var lookupNotFound by remember { mutableStateOf(false) }

    val filteredLevelSuggestions = remember(existingLevels, level) {
        val query = level.trim()
        existingLevels
            .filter { it.isNotBlank() }
            .filter { query.isEmpty() || it.contains(query, ignoreCase = true) }
            .filterNot { it.equals(query, ignoreCase = true) }
            .take(8)
    }

    val canSave = simplified.trim().isNotEmpty() && meaning.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (initialWord == null) R.string.vocab_add_word_title else R.string.vocab_edit_word_title
                )
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = simplified,
                    onValueChange = {
                        simplified = it
                        lookupNotFound = false
                    },
                    label = { Text(stringResource(R.string.vocab_field_hanzi)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (simplified.trim().isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            onClick = {
                                val match = onLookupHanzi(simplified.trim())
                                if (match != null) {
                                    if (traditional.isBlank() && match.traditional != match.simplified) {
                                        traditional = match.traditional
                                    }
                                    if (pinyin.isBlank()) pinyin = match.pinyin
                                    if (meaning.isBlank()) {
                                        meaning = match.primaryMeaning.ifBlank { match.meanings.firstOrNull().orEmpty() }
                                    }
                                    lookupNotFound = false
                                } else {
                                    lookupNotFound = true
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.vocab_autofill_hsk))
                        }
                    }
                    if (lookupNotFound) {
                        Text(
                            text = stringResource(R.string.vocab_autofill_not_found),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = pinyin,
                    onValueChange = { pinyin = it },
                    label = { Text(stringResource(R.string.vocab_field_pinyin)) },
                    placeholder = { Text(stringResource(R.string.vocab_field_pinyin_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = meaning,
                    onValueChange = { meaning = it },
                    label = { Text(stringResource(R.string.vocab_field_meaning)) },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = traditional,
                    onValueChange = { traditional = it },
                    label = { Text(stringResource(R.string.vocab_field_traditional_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = level,
                    onValueChange = { level = it },
                    label = { Text(stringResource(R.string.vocab_field_level_optional)) },
                    placeholder = { Text(stringResource(R.string.vocab_field_level_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (filteredLevelSuggestions.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filteredLevelSuggestions.forEach { suggestion ->
                            AssistChip(
                                onClick = { level = suggestion },
                                label = { Text(suggestion) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val cleanSimp = simplified.trim()
                    val cleanTrad = traditional.trim().ifEmpty { cleanSimp }
                    val rawPinyin = pinyin.trim()
                    val normalizedPinyin = PinyinUtils.numericToToneMarks(rawPinyin)
                    val cleanMeaning = meaning.trim()
                    val updatedMeanings = if (initialWord != null && initialWord.meanings.size > 1) {
                        listOf(cleanMeaning) + initialWord.meanings.drop(1)
                    } else {
                        listOf(cleanMeaning)
                    }
                    val word = VocabWord(
                        id = initialWord?.id ?: 0L,
                        listId = listId,
                        level = level.trim(),
                        simplified = cleanSimp,
                        traditional = cleanTrad,
                        pinyin = normalizedPinyin,
                        pinyinNumeric = if (rawPinyin != normalizedPinyin) rawPinyin else initialWord?.pinyinNumeric.orEmpty(),
                        meanings = updatedMeanings,
                        primaryMeaning = cleanMeaning,
                        radical = initialWord?.radical.orEmpty(),
                        classifiers = initialWord?.classifiers.orEmpty(),
                        pos = initialWord?.pos.orEmpty(),
                        frequency = initialWord?.frequency ?: 0
                    )
                    onSave(word)
                }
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
