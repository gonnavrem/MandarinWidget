package io.github.gonnavrem.mandarinwidget.data.repository

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import io.github.gonnavrem.mandarinwidget.data.db.MandarinDatabaseHelper
import io.github.gonnavrem.mandarinwidget.data.db.MandarinDatabaseHelper.Companion.TABLE_PENDING_PINS
import io.github.gonnavrem.mandarinwidget.data.db.MandarinDatabaseHelper.Companion.TABLE_VOCAB_LISTS
import io.github.gonnavrem.mandarinwidget.data.db.MandarinDatabaseHelper.Companion.TABLE_VOCAB_WORDS
import io.github.gonnavrem.mandarinwidget.data.db.MandarinDatabaseHelper.Companion.TABLE_WIDGET_INSTANCES
import io.github.gonnavrem.mandarinwidget.data.db.MandarinDatabaseHelper.Companion.TABLE_WIDGET_TEMPLATES
import io.github.gonnavrem.mandarinwidget.data.db.MandarinDatabaseHelper.Companion.TABLE_WORD_PROGRESS
import io.github.gonnavrem.mandarinwidget.data.prefs.SettingsStore
import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.VocabList
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetInstanceState
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetTemplate
import io.github.gonnavrem.mandarinwidget.domain.model.WordProgress
import io.github.gonnavrem.mandarinwidget.domain.srs.SrsEngine
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridCalibration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.util.UUID
import kotlin.random.Random

data class PendingPin(
    val token: String,
    val config: WidgetConfig,
    val previewWordId: Long?,
    val createdAt: Long
)

class MandarinRepository(
    private val context: Context,
    private val dbHelper: MandarinDatabaseHelper,
    private val settingsStore: SettingsStore
) {
    private val json = MandarinDatabaseHelper.json

    private val _dataVersion = MutableStateFlow(0L)
    val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()

    private val _isSeeded = MutableStateFlow(false)
    val isSeeded: StateFlow<Boolean> = _isSeeded.asStateFlow()

    val settings: StateFlow<GlobalSettings> = settingsStore.settings
    val launcherGridCalibration: StateFlow<LauncherGridCalibration?> =
        settingsStore.launcherGridCalibration

    private fun notifyDataChanged() {
        _dataVersion.update { it + 1L }
    }

    // -------------------------------------------------------------------------
    // Seeding & Settings
    // -------------------------------------------------------------------------

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        ensureSeededBlocking()
    }

    fun ensureSeededBlocking() {
        val seededNow = dbHelper.seedIfNeeded(context)
        _isSeeded.value = true
        if (seededNow) {
            notifyDataChanged()
        }
    }

    fun currentSettings(): GlobalSettings = settingsStore.current()

    fun updateSettings(transform: (GlobalSettings) -> GlobalSettings): GlobalSettings {
        return settingsStore.update(transform)
    }

    fun currentLauncherGridCalibration(): LauncherGridCalibration? {
        return settingsStore.currentLauncherGridCalibration()
    }

    fun saveLauncherGridCalibration(calibration: LauncherGridCalibration): LauncherGridCalibration {
        return settingsStore.saveLauncherGridCalibration(calibration)
    }

    // -------------------------------------------------------------------------
    // Vocabulary Lists & Level Structure
    // -------------------------------------------------------------------------

    fun observeLists(): Flow<List<VocabList>> =
        _dataVersion.map { getAllLists() }.flowOn(Dispatchers.IO)

    fun getAllLists(): List<VocabList> {
        val db = dbHelper.readableDatabase
        val result = ArrayList<VocabList>()
        db.rawQuery(
            """
            SELECT id, name, description, is_builtin, created_at
            FROM $TABLE_VOCAB_LISTS
            ORDER BY
                CASE id
                    WHEN '${BuiltinListIds.HSK3}' THEN 0
                    WHEN '${BuiltinListIds.HSK2}' THEN 1
                    ELSE 2
                END,
                created_at DESC,
                name COLLATE NOCASE ASC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursor.toVocabList())
            }
        }
        return result
    }

    fun getListById(listId: String): VocabList? {
        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT id, name, description, is_builtin, created_at FROM $TABLE_VOCAB_LISTS WHERE id = ? LIMIT 1",
            arrayOf(listId)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toVocabList() else null
        }
    }

    fun getListLevelsWithCounts(listId: String): Map<String, Int> {
        val db = dbHelper.readableDatabase
        val counts = LinkedHashMap<String, Int>()
        db.rawQuery(
            "SELECT level, COUNT(*) FROM $TABLE_VOCAB_WORDS WHERE list_id = ? GROUP BY level",
            arrayOf(listId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                counts[cursor.getString(0)] = cursor.getInt(1)
            }
        }
        return PoolSelector.analyzeLevelCounts(counts).levelCounts
    }

    fun getListStructure(listId: String): ListStructure {
        val db = dbHelper.readableDatabase
        val counts = LinkedHashMap<String, Int>()
        db.rawQuery(
            "SELECT level, COUNT(*) FROM $TABLE_VOCAB_WORDS WHERE list_id = ? GROUP BY level",
            arrayOf(listId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                counts[cursor.getString(0)] = cursor.getInt(1)
            }
        }
        return PoolSelector.analyzeLevelCounts(counts)
    }

    fun createCustomList(
        name: String,
        description: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): VocabList {
        val list = VocabList(
            id = "custom_${UUID.randomUUID()}",
            name = name.trim(),
            description = description.trim(),
            isBuiltin = false,
            createdAt = nowMillis
        )
        val values = ContentValues().apply {
            put("id", list.id)
            put("name", list.name)
            put("description", list.description)
            put("is_builtin", 0)
            put("created_at", list.createdAt)
        }
        dbHelper.writableDatabase.insertOrThrow(TABLE_VOCAB_LISTS, null, values)
        notifyDataChanged()
        return list
    }

    fun updateCustomList(listId: String, name: String, description: String): Boolean {
        val values = ContentValues().apply {
            put("name", name.trim())
            put("description", description.trim())
        }
        val rows = dbHelper.writableDatabase.update(
            TABLE_VOCAB_LISTS,
            values,
            "id = ? AND is_builtin = 0",
            arrayOf(listId)
        )
        if (rows > 0) {
            notifyDataChanged()
            return true
        }
        return false
    }

    fun deleteCustomList(listId: String): Boolean {
        val db = dbHelper.writableDatabase
        var deleted = false
        db.beginTransaction()
        try {
            val rows = db.delete(
                TABLE_VOCAB_LISTS,
                "id = ? AND is_builtin = 0",
                arrayOf(listId)
            )
            if (rows > 0) {
                // Explicit cleanup in addition to ON DELETE CASCADE.
                db.delete(TABLE_VOCAB_WORDS, "list_id = ?", arrayOf(listId))
                db.setTransactionSuccessful()
                deleted = true
            }
        } finally {
            db.endTransaction()
        }
        if (deleted) {
            notifyDataChanged()
        }
        return deleted
    }

    // -------------------------------------------------------------------------
    // Vocabulary Words
    // -------------------------------------------------------------------------

    fun getWordsForList(listId: String, level: String? = null): List<VocabWord> {
        val db = dbHelper.readableDatabase
        val result = ArrayList<VocabWord>()
        val sql: String
        val args: Array<String>
        if (level == null) {
            sql = "SELECT $WORD_COLUMNS FROM $TABLE_VOCAB_WORDS WHERE list_id = ? ORDER BY level ASC, frequency ASC, id ASC"
            args = arrayOf(listId)
        } else {
            sql = "SELECT $WORD_COLUMNS FROM $TABLE_VOCAB_WORDS WHERE list_id = ? AND level = ? ORDER BY frequency ASC, id ASC"
            args = arrayOf(listId, level)
        }
        db.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursor.toVocabWord())
            }
        }
        return result
    }

    fun getWordById(wordId: Long): VocabWord? {
        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT $WORD_COLUMNS FROM $TABLE_VOCAB_WORDS WHERE id = ? LIMIT 1",
            arrayOf(wordId.toString())
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toVocabWord() else null
        }
    }

    fun findWordsByHanzi(hanzi: String): List<VocabWord> {
        val trimmed = hanzi.trim()
        if (trimmed.isEmpty()) return emptyList()
        val db = dbHelper.readableDatabase
        val result = ArrayList<VocabWord>()
        db.rawQuery(
            """
            SELECT $WORD_COLUMNS FROM $TABLE_VOCAB_WORDS
            WHERE simplified = ? OR traditional = ?
            ORDER BY
                CASE list_id
                    WHEN '${BuiltinListIds.HSK3}' THEN 0
                    WHEN '${BuiltinListIds.HSK2}' THEN 1
                    ELSE 2
                END,
                frequency ASC,
                id ASC
            """.trimIndent(),
            arrayOf(trimmed, trimmed)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursor.toVocabWord())
            }
        }
        return result
    }

    /**
     * Looks up a dictionary entry by simplified or traditional Hanzi, prioritizing built-in HSK data.
     * Used by local dictionary enrichment when importing custom lists.
     */
    fun lookupDictionaryEntry(hanzi: String): VocabWord? {
        return findWordsByHanzi(hanzi).firstOrNull()
    }

    fun searchWords(query: String, listId: String? = null, limit: Int = 200): List<VocabWord> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return if (listId != null) getWordsForList(listId).take(limit) else emptyList()
        }
        val escaped = trimmed
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        val pattern = "%$escaped%"

        val db = dbHelper.readableDatabase
        val result = ArrayList<VocabWord>()
        val listClause = if (listId != null) "list_id = ? AND " else ""
        val sql = """
            SELECT $WORD_COLUMNS FROM $TABLE_VOCAB_WORDS
            WHERE $listClause(
                simplified LIKE ? ESCAPE '\'
                OR traditional LIKE ? ESCAPE '\'
                OR pinyin LIKE ? ESCAPE '\'
                OR pinyin_numeric LIKE ? ESCAPE '\'
                OR primary_meaning LIKE ? ESCAPE '\'
                OR meanings_json LIKE ? ESCAPE '\'
            )
            ORDER BY
                CASE WHEN simplified = ? OR traditional = ? THEN 0 ELSE 1 END,
                frequency ASC,
                id ASC
            LIMIT ?
        """.trimIndent()

        val args = ArrayList<String>(10)
        if (listId != null) args.add(listId)
        repeat(6) { args.add(pattern) }
        args.add(trimmed)
        args.add(trimmed)
        args.add(limit.coerceAtLeast(1).toString())

        db.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursor.toVocabWord())
            }
        }
        return result
    }

    fun insertWord(word: VocabWord): Long {
        val id = dbHelper.writableDatabase.insertOrThrow(
            TABLE_VOCAB_WORDS,
            null,
            word.toContentValues()
        )
        notifyDataChanged()
        return id
    }

    fun insertWords(words: List<VocabWord>): List<Long> {
        if (words.isEmpty()) return emptyList()
        val db = dbHelper.writableDatabase
        val insertedIds = ArrayList<Long>(words.size)
        db.beginTransaction()
        try {
            for (word in words) {
                insertedIds.add(db.insertOrThrow(TABLE_VOCAB_WORDS, null, word.toContentValues()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyDataChanged()
        return insertedIds
    }

    fun updateWord(word: VocabWord): Boolean {
        val rows = dbHelper.writableDatabase.update(
            TABLE_VOCAB_WORDS,
            word.toContentValues(),
            "id = ?",
            arrayOf(word.id.toString())
        )
        if (rows > 0) {
            notifyDataChanged()
            return true
        }
        return false
    }

    fun deleteWord(wordId: Long): Boolean {
        val rows = dbHelper.writableDatabase.delete(
            TABLE_VOCAB_WORDS,
            "id = ?",
            arrayOf(wordId.toString())
        )
        if (rows > 0) {
            notifyDataChanged()
            return true
        }
        return false
    }

    // -------------------------------------------------------------------------
    // Pool Engine & Live Stats
    // -------------------------------------------------------------------------

    fun getDeduplicatedPool(selectedSources: Map<String, SelectedListScope>): List<VocabWord> {
        if (selectedSources.isEmpty()) return emptyList()

        val whereParts = ArrayList<String>(selectedSources.size)
        val args = ArrayList<String>()

        for ((listId, scope) in selectedSources) {
            if (scope.includeAll) {
                whereParts.add("list_id = ?")
                args.add(listId)
            } else if (scope.levels.isNotEmpty()) {
                val placeholders = scope.levels.joinToString(",") { "?" }
                whereParts.add("(list_id = ? AND level IN ($placeholders))")
                args.add(listId)
                args.addAll(scope.levels)
            }
        }

        if (whereParts.isEmpty()) return emptyList()

        val sql = """
            SELECT $WORD_COLUMNS FROM $TABLE_VOCAB_WORDS
            WHERE ${whereParts.joinToString(" OR ")}
            ORDER BY
                CASE list_id
                    WHEN '${BuiltinListIds.HSK3}' THEN 0
                    WHEN '${BuiltinListIds.HSK2}' THEN 1
                    ELSE 2
                END,
                id ASC
        """.trimIndent()

        val rawCandidates = ArrayList<VocabWord>()
        dbHelper.readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                rawCandidates.add(cursor.toVocabWord())
            }
        }
        return PoolSelector.buildDeduplicatedPool(rawCandidates, selectedSources)
    }

    fun getPoolStats(
        selectedSources: Map<String, SelectedListScope>,
        respectCooldown: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): PoolStats {
        val pool = getDeduplicatedPool(selectedSources)
        val progress = getAllProgress()
        return PoolSelector.computePoolStats(
            deduplicatedPool = pool,
            progressBySimplified = progress,
            respectCooldown = respectCooldown,
            nowMillis = nowMillis
        )
    }

    fun observePoolStats(
        selectedSources: Map<String, SelectedListScope>,
        respectCooldown: Boolean
    ): Flow<PoolStats> =
        _dataVersion.map {
            getPoolStats(selectedSources, respectCooldown)
        }.flowOn(Dispatchers.IO)

    fun pickNextWordForConfig(
        config: WidgetConfig,
        recentWordIds: List<Long>,
        nowMillis: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): VocabWord? {
        val pool = getDeduplicatedPool(config.selectedSources)
        val progress = getAllProgress()
        return PoolSelector.selectNextWord(
            deduplicatedPool = pool,
            progressBySimplified = progress,
            respectCooldown = config.respectCooldown,
            recentWordIds = recentWordIds,
            nowMillis = nowMillis,
            random = random
        )
    }

    // -------------------------------------------------------------------------
    // SRS Progress & Favorites
    // -------------------------------------------------------------------------

    fun observeProgress(): Flow<Map<String, WordProgress>> =
        _dataVersion.map { getAllProgress() }.flowOn(Dispatchers.IO)

    fun getWordProgress(simplified: String): WordProgress? {
        dbHelper.readableDatabase.rawQuery(
            "SELECT $PROGRESS_COLUMNS FROM $TABLE_WORD_PROGRESS WHERE simplified = ? LIMIT 1",
            arrayOf(simplified)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toWordProgress() else null
        }
    }

    fun getAllProgress(): Map<String, WordProgress> {
        val result = HashMap<String, WordProgress>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT $PROGRESS_COLUMNS FROM $TABLE_WORD_PROGRESS",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val progress = cursor.toWordProgress()
                result[progress.simplified] = progress
            }
        }
        return result
    }

    fun markWordKnown(
        simplified: String,
        nowMillis: Long = System.currentTimeMillis()
    ): WordProgress {
        val current = getWordProgress(simplified)
        val preset = settingsStore.current().srsPreset
        val updated = SrsEngine.markKnown(
            current = current,
            simplified = simplified,
            preset = preset,
            nowMillis = nowMillis
        )
        upsertWordProgress(updated)
        return updated
    }

    fun recordWordShown(
        simplified: String,
        nowMillis: Long = System.currentTimeMillis()
    ): WordProgress {
        val base = getWordProgress(simplified) ?: WordProgress(simplified = simplified)
        val updated = base.copy(
            lastSeenAt = nowMillis,
            timesShown = base.timesShown + 1
        )
        upsertWordProgress(updated)
        return updated
    }

    fun toggleFavorite(simplified: String): WordProgress {
        val base = getWordProgress(simplified) ?: WordProgress(simplified = simplified)
        val updated = base.copy(isFavorite = !base.isFavorite)
        upsertWordProgress(updated)
        return updated
    }

    fun resetWordProgress(simplified: String): WordProgress? {
        val current = getWordProgress(simplified) ?: return null
        val reset = SrsEngine.resetProgress(current)
        upsertWordProgress(reset)
        return reset
    }

    fun resetAllSrsProgress() {
        val values = ContentValues().apply {
            put("known_streak", 0)
            put("cooldown_until", 0L)
            put("is_mastered", 0)
        }
        dbHelper.writableDatabase.update(TABLE_WORD_PROGRESS, values, null, null)
        notifyDataChanged()
    }

    private fun upsertWordProgress(progress: WordProgress) {
        val values = ContentValues().apply {
            put("simplified", progress.simplified)
            put("known_streak", progress.knownStreak)
            put("cooldown_until", progress.cooldownUntil)
            put("is_mastered", if (progress.isMastered) 1 else 0)
            put("is_favorite", if (progress.isFavorite) 1 else 0)
            put("last_seen_at", progress.lastSeenAt)
            put("times_shown", progress.timesShown)
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            TABLE_WORD_PROGRESS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        notifyDataChanged()
    }

    // -------------------------------------------------------------------------
    // Widget Instances
    // -------------------------------------------------------------------------

    fun observeWidgetInstances(): Flow<List<WidgetInstanceState>> =
        _dataVersion.map { getAllWidgetInstances() }.flowOn(Dispatchers.IO)

    fun getWidgetInstance(widgetId: Int): WidgetInstanceState? {
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT widget_id, config_json, current_word_id, reveal_stage, last_rotated_at, recent_word_ids_json
            FROM $TABLE_WIDGET_INSTANCES
            WHERE widget_id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(widgetId.toString())
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toWidgetInstanceState() else null
        }
    }

    fun getAllWidgetInstances(): List<WidgetInstanceState> {
        val result = ArrayList<WidgetInstanceState>()
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT widget_id, config_json, current_word_id, reveal_stage, last_rotated_at, recent_word_ids_json
            FROM $TABLE_WIDGET_INSTANCES
            ORDER BY widget_id ASC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursor.toWidgetInstanceState())
            }
        }
        return result
    }

    fun upsertWidgetInstance(state: WidgetInstanceState) {
        val values = ContentValues().apply {
            put("widget_id", state.widgetId)
            put("config_json", json.encodeToString(state.config))
            if (state.currentWordId != null) {
                put("current_word_id", state.currentWordId)
            } else {
                putNull("current_word_id")
            }
            put("reveal_stage", state.revealStage)
            put("last_rotated_at", state.lastRotatedAt)
            put("recent_word_ids_json", json.encodeToString(state.recentWordIds))
        }
        dbHelper.writableDatabase.insertWithOnConflict(
            TABLE_WIDGET_INSTANCES,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        notifyDataChanged()
    }

    fun deleteWidgetInstance(widgetId: Int): Boolean {
        val rows = dbHelper.writableDatabase.delete(
            TABLE_WIDGET_INSTANCES,
            "widget_id = ?",
            arrayOf(widgetId.toString())
        )
        if (rows > 0) {
            notifyDataChanged()
            return true
        }
        return false
    }

    fun rotateWidgetWord(
        widgetId: Int,
        nowMillis: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): Pair<WidgetInstanceState, VocabWord?>? {
        val currentState = getWidgetInstance(widgetId) ?: return null
        val pickedWord = pickNextWordForConfig(
            config = currentState.config,
            recentWordIds = currentState.recentWordIds,
            nowMillis = nowMillis,
            random = random
        )
        val nextRecent = if (pickedWord != null) {
            PoolSelector.appendRecentWordId(currentState.recentWordIds, pickedWord.id)
        } else {
            currentState.recentWordIds
        }
        val updatedState = currentState.copy(
            currentWordId = pickedWord?.id,
            revealStage = 0,
            lastRotatedAt = nowMillis,
            recentWordIds = nextRecent
        )
        upsertWidgetInstance(updatedState)
        if (pickedWord != null) {
            recordWordShown(pickedWord.simplified, nowMillis)
        }
        return updatedState to pickedWord
    }

    // -------------------------------------------------------------------------
    // Widget Templates
    // -------------------------------------------------------------------------

    fun observeTemplates(): Flow<List<WidgetTemplate>> =
        _dataVersion.map { getAllTemplates() }.flowOn(Dispatchers.IO)

    fun getAllTemplates(): List<WidgetTemplate> {
        val result = ArrayList<WidgetTemplate>()
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT id, name, is_builtin, config_json, created_at
            FROM $TABLE_WIDGET_TEMPLATES
            ORDER BY is_builtin DESC, created_at DESC, name COLLATE NOCASE ASC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursor.toWidgetTemplate())
            }
        }
        return result
    }

    fun getTemplateById(id: String): WidgetTemplate? {
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, name, is_builtin, config_json, created_at FROM $TABLE_WIDGET_TEMPLATES WHERE id = ? LIMIT 1",
            arrayOf(id)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toWidgetTemplate() else null
        }
    }

    fun saveCustomTemplate(
        name: String,
        config: WidgetConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): WidgetTemplate {
        val trimmedName = name.trim()
        val template = WidgetTemplate(
            id = "tpl_${UUID.randomUUID()}",
            name = trimmedName,
            isBuiltin = false,
            config = config.copy(name = trimmedName),
            createdAt = nowMillis
        )
        val values = ContentValues().apply {
            put("id", template.id)
            put("name", template.name)
            put("is_builtin", 0)
            put("config_json", json.encodeToString(template.config))
            put("created_at", template.createdAt)
        }
        dbHelper.writableDatabase.insertOrThrow(TABLE_WIDGET_TEMPLATES, null, values)
        notifyDataChanged()
        return template
    }

    fun deleteCustomTemplate(id: String): Boolean {
        val rows = dbHelper.writableDatabase.delete(
            TABLE_WIDGET_TEMPLATES,
            "id = ? AND is_builtin = 0",
            arrayOf(id)
        )
        if (rows > 0) {
            notifyDataChanged()
            return true
        }
        return false
    }

    // -------------------------------------------------------------------------
    // Pending Pins
    // -------------------------------------------------------------------------

    fun savePendingPin(
        config: WidgetConfig,
        previewWordId: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): PendingPin {
        val pin = PendingPin(
            token = UUID.randomUUID().toString(),
            config = config,
            previewWordId = previewWordId,
            createdAt = nowMillis
        )
        val values = ContentValues().apply {
            put("token", pin.token)
            put("config_json", json.encodeToString(pin.config))
            if (pin.previewWordId != null) {
                put("preview_word_id", pin.previewWordId)
            } else {
                putNull("preview_word_id")
            }
            put("created_at", pin.createdAt)
        }
        dbHelper.writableDatabase.insertOrThrow(TABLE_PENDING_PINS, null, values)
        notifyDataChanged()
        return pin
    }

    fun consumePendingPin(token: String): PendingPin? {
        val db = dbHelper.writableDatabase
        var consumed: PendingPin? = null
        db.beginTransaction()
        try {
            val pin = db.rawQuery(
                "SELECT token, config_json, preview_word_id, created_at FROM $TABLE_PENDING_PINS WHERE token = ? LIMIT 1",
                arrayOf(token)
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.toPendingPin() else null
            }
            if (pin != null) {
                db.delete(TABLE_PENDING_PINS, "token = ?", arrayOf(token))
                db.setTransactionSuccessful()
                consumed = pin
            }
        } finally {
            db.endTransaction()
        }
        if (consumed != null) {
            notifyDataChanged()
        }
        return consumed
    }

    fun pruneExpiredPendingPins(
        maxAgeMillis: Long = 24L * 60L * 60L * 1000L,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val cutoff = nowMillis - maxAgeMillis
        val deleted = dbHelper.writableDatabase.delete(
            TABLE_PENDING_PINS,
            "created_at < ?",
            arrayOf(cutoff.toString())
        )
        if (deleted > 0) {
            notifyDataChanged()
        }
        return deleted
    }

    // -------------------------------------------------------------------------
    // Cursor / ContentValues Mappers
    // -------------------------------------------------------------------------

    private fun VocabWord.toContentValues(): ContentValues = ContentValues().apply {
        put("list_id", listId)
        put("level", level)
        put("simplified", simplified)
        put("traditional", traditional.ifEmpty { simplified })
        put("pinyin", pinyin)
        put("pinyin_numeric", pinyinNumeric)
        put("meanings_json", json.encodeToString(meanings))
        put("primary_meaning", primaryMeaning.ifEmpty { meanings.firstOrNull().orEmpty() })
        put("radical", radical)
        put("classifiers_json", json.encodeToString(classifiers))
        put("pos_json", json.encodeToString(pos))
        put("frequency", frequency)
    }

    private fun Cursor.toVocabList(): VocabList = VocabList(
        id = getString(0),
        name = getString(1),
        description = getString(2),
        isBuiltin = getInt(3) != 0,
        createdAt = getLong(4)
    )

    private fun Cursor.toVocabWord(): VocabWord = VocabWord(
        id = getLong(0),
        listId = getString(1),
        level = getString(2),
        simplified = getString(3),
        traditional = getString(4),
        pinyin = getString(5),
        pinyinNumeric = getString(6),
        meanings = json.decodeFromString(getString(7)),
        primaryMeaning = getString(8),
        radical = getString(9),
        classifiers = json.decodeFromString(getString(10)),
        pos = json.decodeFromString(getString(11)),
        frequency = getInt(12)
    )

    private fun Cursor.toWordProgress(): WordProgress = WordProgress(
        simplified = getString(0),
        knownStreak = getInt(1),
        cooldownUntil = getLong(2),
        isMastered = getInt(3) != 0,
        isFavorite = getInt(4) != 0,
        lastSeenAt = getLong(5),
        timesShown = getInt(6)
    )

    private fun Cursor.toWidgetInstanceState(): WidgetInstanceState = WidgetInstanceState(
        widgetId = getInt(0),
        config = json.decodeFromString(getString(1)),
        currentWordId = if (isNull(2)) null else getLong(2),
        revealStage = getInt(3),
        lastRotatedAt = getLong(4),
        recentWordIds = json.decodeFromString(getString(5))
    )

    private fun Cursor.toWidgetTemplate(): WidgetTemplate = WidgetTemplate(
        id = getString(0),
        name = getString(1),
        isBuiltin = getInt(2) != 0,
        config = json.decodeFromString(getString(3)),
        createdAt = getLong(4)
    )

    private fun Cursor.toPendingPin(): PendingPin = PendingPin(
        token = getString(0),
        config = json.decodeFromString(getString(1)),
        previewWordId = if (isNull(2)) null else getLong(2),
        createdAt = getLong(3)
    )

    companion object {
        private const val WORD_COLUMNS =
            "id, list_id, level, simplified, traditional, pinyin, pinyin_numeric, " +
                "meanings_json, primary_meaning, radical, classifiers_json, pos_json, frequency"

        private const val PROGRESS_COLUMNS =
            "simplified, known_streak, cooldown_until, is_mastered, is_favorite, last_seen_at, times_shown"
    }
}
