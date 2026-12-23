package io.github.gonnavrem.mandarinwidget.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.presets.BuiltInPresets
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.FileNotFoundException
import java.io.InputStream

class MandarinDatabaseHelper(
    context: Context,
    databaseName: String = DATABASE_NAME
) : SQLiteOpenHelper(context.applicationContext, databaseName, null, DATABASE_VERSION) {

    private val seedLock = Any()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_VOCAB_LISTS (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                is_builtin INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_VOCAB_WORDS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                list_id TEXT NOT NULL,
                level TEXT NOT NULL,
                simplified TEXT NOT NULL,
                traditional TEXT NOT NULL,
                pinyin TEXT NOT NULL,
                pinyin_numeric TEXT NOT NULL,
                meanings_json TEXT NOT NULL,
                primary_meaning TEXT NOT NULL,
                radical TEXT NOT NULL,
                classifiers_json TEXT NOT NULL,
                pos_json TEXT NOT NULL,
                frequency INTEGER NOT NULL,
                FOREIGN KEY(list_id) REFERENCES $TABLE_VOCAB_LISTS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL("CREATE INDEX idx_vocab_words_list_level ON $TABLE_VOCAB_WORDS(list_id, level)")
        db.execSQL("CREATE INDEX idx_vocab_words_simplified ON $TABLE_VOCAB_WORDS(simplified)")
        db.execSQL("CREATE INDEX idx_vocab_words_traditional ON $TABLE_VOCAB_WORDS(traditional)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_WORD_PROGRESS (
                simplified TEXT PRIMARY KEY,
                known_streak INTEGER NOT NULL,
                cooldown_until INTEGER NOT NULL,
                is_mastered INTEGER NOT NULL,
                is_favorite INTEGER NOT NULL,
                last_seen_at INTEGER NOT NULL,
                times_shown INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_WIDGET_INSTANCES (
                widget_id INTEGER PRIMARY KEY,
                config_json TEXT NOT NULL,
                current_word_id INTEGER,
                reveal_stage INTEGER NOT NULL,
                last_rotated_at INTEGER NOT NULL,
                recent_word_ids_json TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_WIDGET_TEMPLATES (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                is_builtin INTEGER NOT NULL,
                config_json TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_PENDING_PINS (
                token TEXT PRIMARY KEY,
                config_json TEXT NOT NULL,
                preview_word_id INTEGER,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema version 1: no migrations yet.
    }

    /**
     * Atomically and idempotently seeds built-in HSK 2.0/3.0 vocabulary and built-in templates.
     * Returns true if seeding wrote data, false if everything was already present.
     */
    fun seedIfNeeded(context: Context): Boolean = synchronized(seedLock) {
        val db = writableDatabase
        val hsk2Count = countWordsInList(db, BuiltinListIds.HSK2)
        val hsk3Count = countWordsInList(db, BuiltinListIds.HSK3)
        val needHskSeed = hsk2Count == 0 || hsk3Count == 0
        val missingPresets = findMissingBuiltinPresets(db)

        if (!needHskSeed && missingPresets.isEmpty()) {
            return@synchronized false
        }

        val parsedHsk = if (needHskSeed) {
            openHskAssetStream(context).use { inputStream ->
                HskSeedParser.parseStream(inputStream)
            }
        } else {
            null
        }

        db.beginTransaction()
        try {
            if (parsedHsk != null) {
                db.delete(
                    TABLE_VOCAB_WORDS,
                    "list_id IN (?, ?)",
                    arrayOf(BuiltinListIds.HSK2, BuiltinListIds.HSK3)
                )
                upsertBuiltinList(db, HskSeedParser.HSK2_LIST)
                upsertBuiltinList(db, HskSeedParser.HSK3_LIST)

                val insertStmt = db.compileStatement(
                    """
                    INSERT INTO $TABLE_VOCAB_WORDS (
                        list_id, level, simplified, traditional, pinyin, pinyin_numeric,
                        meanings_json, primary_meaning, radical, classifiers_json, pos_json, frequency
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent()
                )
                try {
                    for (word in parsedHsk.words) {
                        insertStmt.clearBindings()
                        insertStmt.bindString(1, word.listId)
                        insertStmt.bindString(2, word.level)
                        insertStmt.bindString(3, word.simplified)
                        insertStmt.bindString(4, word.traditional)
                        insertStmt.bindString(5, word.pinyin)
                        insertStmt.bindString(6, word.pinyinNumeric)
                        insertStmt.bindString(7, json.encodeToString(word.meanings))
                        insertStmt.bindString(8, word.primaryMeaning)
                        insertStmt.bindString(9, word.radical)
                        insertStmt.bindString(10, json.encodeToString(word.classifiers))
                        insertStmt.bindString(11, json.encodeToString(word.pos))
                        insertStmt.bindLong(12, word.frequency.toLong())
                        insertStmt.executeInsert()
                    }
                } finally {
                    insertStmt.close()
                }
            }

            for (preset in missingPresets) {
                val values = ContentValues().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("is_builtin", 1)
                    put("config_json", json.encodeToString(preset.config))
                    put("created_at", preset.createdAt)
                }
                db.insertWithOnConflict(
                    TABLE_WIDGET_TEMPLATES,
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_IGNORE
                )
            }

            db.setTransactionSuccessful()
            true
        } finally {
            db.endTransaction()
        }
    }

    private fun openHskAssetStream(context: Context): InputStream {
        // AGP automatically decompresses .gz assets during mergeAssets, packaging
        // hsk_complete.json.gz as hsk_complete.json inside the APK.
        return try {
            context.assets.open(HskSeedParser.PACKAGED_ASSET_FILE_NAME)
        } catch (_: FileNotFoundException) {
            context.assets.open(HskSeedParser.ASSET_FILE_NAME)
        }
    }

    private fun upsertBuiltinList(
        db: SQLiteDatabase,
        list: io.github.gonnavrem.mandarinwidget.domain.model.VocabList
    ) {
        val values = ContentValues().apply {
            put("id", list.id)
            put("name", list.name)
            put("description", list.description)
            put("is_builtin", 1)
            put("created_at", list.createdAt)
        }
        db.insertWithOnConflict(
            TABLE_VOCAB_LISTS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun countWordsInList(db: SQLiteDatabase, listId: String): Int {
        db.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_VOCAB_WORDS WHERE list_id = ?",
            arrayOf(listId)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun findMissingBuiltinPresets(db: SQLiteDatabase) =
        BuiltInPresets.all.filter { preset ->
            db.rawQuery(
                "SELECT 1 FROM $TABLE_WIDGET_TEMPLATES WHERE id = ? LIMIT 1",
                arrayOf(preset.id)
            ).use { cursor ->
                !cursor.moveToFirst()
            }
        }

    companion object {
        const val DATABASE_NAME = "mandarin_widget.db"
        const val DATABASE_VERSION = 1

        const val TABLE_VOCAB_LISTS = "vocab_lists"
        const val TABLE_VOCAB_WORDS = "vocab_words"
        const val TABLE_WORD_PROGRESS = "word_progress"
        const val TABLE_WIDGET_INSTANCES = "widget_instances"
        const val TABLE_WIDGET_TEMPLATES = "widget_templates"
        const val TABLE_PENDING_PINS = "pending_pins"

        val json: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
