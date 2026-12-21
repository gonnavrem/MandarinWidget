# Phase Handoff

- **Completed Phase:** Phase 2 — Local SQLite Storage, HSK Seeding & Pool Repository
- **Next Phase:** Phase 3 — Smart Flexible Vocabulary Importer & Exporter

## Deviations from SPEC / PLAN
- None.

## Key Contracts / Signatures for Next Phase
- `MandarinRepository.lookupDictionaryEntry(hanzi: String): VocabWord?` — queries `simplified` or `traditional` prioritizing `hsk3` -> `hsk2` -> custom lists by frequency; matches Phase 3 local enrichment callback needs.
- `MandarinRepository.createCustomList(name, description, nowMillis)` and `MandarinRepository.insertWords(words: List<VocabWord>): List<Long>` — transactional batch insert for imported entries.
- `MandarinRepository.getWordsForList(listId: String, level: String? = null): List<VocabWord>` — data source for exporting lists.
- `VocabWord.level` invariant: `""` for unleveled entries; `traditional` falls back to `simplified` and `primaryMeaning` falls back to `meanings.firstOrNull().orEmpty()` on DB insert.
- `PoolSelector.analyzeListStructure` / `MandarinRepository.getListStructure(listId)` exposes `ListStructure(isFlat, namedLevels, hasUnleveled, levelCounts, totalCount)` and `selectableLevels` (empty for flat lists, `namedLevels + ""` for mixed lists).
- `PinyinUtils.numericToToneMarks(input: String): String` — ready for pinyin normalization during import.
- `MandarinApplication.from(context).container` exposes `databaseHelper`, `settingsStore`, `repository`, and `applicationScope`.

## Environment / Build Gotchas
- JVM unit tests run with working directory `app/` (or repo root depending on runner); resolve bundled assets relative to `src/main/assets/` with `app/src/main/assets/` fallback.
- `org.gradle.configuration-cache=true` is active and reusing cache cleanly across `testDebugUnitTest` and `assembleDebug`.

## Deferred Items (with Target Phase)
- None.

## Proposed SPEC.md Updates (Pending Approval)
- None.
