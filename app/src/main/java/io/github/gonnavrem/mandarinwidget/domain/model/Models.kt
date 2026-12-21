package io.github.gonnavrem.mandarinwidget.domain.model

import kotlinx.serialization.Serializable

object BuiltinListIds {
    const val HSK2 = "hsk2"
    const val HSK3 = "hsk3"
}

@Serializable
enum class ScriptMode {
    SIMPLIFIED,
    TRADITIONAL,
    SIMPLIFIED_WITH_TRADITIONAL
}

@Serializable
enum class DisplayMode {
    FULL_CARD,
    HIDDEN_PROGRESSIVE,
    HIDDEN_ALL_AT_ONCE
}

@Serializable
enum class RotationMode {
    MANUAL,
    AUTO,
    HYBRID
}

@Serializable
enum class ManualControlStyle {
    REROLL_AND_KNOWN,
    REROLL_ONLY,
    NONE
}

@Serializable
enum class HanziFont(val assetFileName: String?) {
    SYSTEM_SANS(null),
    KAITI_WENKAI("lxgw_wenkai_lite.ttf"),
    SONGTI_SERIF("zcool_xiaowei.ttf"),
    BRUSH_CALLIGRAPHY("ma_shan_zheng.ttf")
}

@Serializable
enum class ToneColorTarget {
    NONE,
    PINYIN_ONLY,
    HANZI_ONLY,
    BOTH
}

@Serializable
enum class TonePalette {
    PLECO_CLASSIC,
    PASTEL_SOFT,
    HIGH_CONTRAST,
    INK_WARM
}

@Serializable
enum class ColorSchemeMode {
    MATERIAL_YOU,
    PRESET,
    CUSTOM
}

@Serializable
enum class BackgroundStyle {
    MATERIAL_YOU_SURFACE,
    SOLID,
    GRADIENT
}

@Serializable
enum class HanziTapAction {
    IN_APP_DETAIL,
    DIRECT_PLECO,
    DIRECT_WEB
}

@Serializable
enum class WebDictionary {
    MDBG,
    WIKTIONARY,
    DONG_CHINESE,
    YELLOWBRIDGE,
    CUSTOM
}

@Serializable
enum class SrsPreset {
    STANDARD,
    RELAXED,
    INTENSIVE
}

@Serializable
enum class WidgetBreakpoint {
    COMPACT,
    WIDE_STRIP,
    SQUARE,
    EXPANDED_CARD
}

@Serializable
data class VocabList(
    val id: String,
    val name: String,
    val description: String = "",
    val isBuiltin: Boolean = false,
    val createdAt: Long = 0L
)

@Serializable
data class VocabWord(
    val id: Long = 0L,
    val listId: String,
    val level: String = "",
    val simplified: String,
    val traditional: String = "",
    val pinyin: String = "",
    val pinyinNumeric: String = "",
    val meanings: List<String> = emptyList(),
    val primaryMeaning: String = "",
    val radical: String = "",
    val classifiers: List<String> = emptyList(),
    val pos: List<String> = emptyList(),
    val frequency: Int = 0
)

@Serializable
data class WordProgress(
    val simplified: String,
    val knownStreak: Int = 0,
    val cooldownUntil: Long = 0L,
    val isMastered: Boolean = false,
    val isFavorite: Boolean = false,
    val lastSeenAt: Long = 0L,
    val timesShown: Int = 0
)

@Serializable
data class SelectedListScope(
    val includeAll: Boolean = true,
    val levels: Set<String> = emptySet()
)

@Serializable
data class WidgetConfig(
    val name: String = "",
    val selectedSources: Map<String, SelectedListScope> = mapOf(
        BuiltinListIds.HSK3 to SelectedListScope(
            includeAll = false,
            levels = setOf("HSK 1")
        )
    ),
    val scriptMode: ScriptMode = ScriptMode.SIMPLIFIED,
    val displayMode: DisplayMode = DisplayMode.FULL_CARD,
    val rotationMode: RotationMode = RotationMode.HYBRID,
    val autoIntervalMinutes: Int = 60,
    val manualControlStyle: ManualControlStyle = ManualControlStyle.REROLL_AND_KNOWN,
    val respectCooldown: Boolean = true,
    val showTtsButton: Boolean = false,
    val showLevelBadge: Boolean = true,
    val hanziFont: HanziFont = HanziFont.SYSTEM_SANS,
    val hanziSizeSp: Float = 36f,
    val pinyinSizeSp: Float = 15f,
    val meaningSizeSp: Float = 13f,
    val toneColorTarget: ToneColorTarget = ToneColorTarget.PINYIN_ONLY,
    val tonePalette: TonePalette = TonePalette.PLECO_CLASSIC,
    val colorSchemeMode: ColorSchemeMode = ColorSchemeMode.MATERIAL_YOU,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.MATERIAL_YOU_SURFACE,
    val backgroundColorArgb: Int = 0xFF1C1B1F.toInt(),
    val backgroundGradientEndArgb: Int = 0xFF2B2930.toInt(),
    val gradientAngleDegrees: Float = 135f,
    val backgroundOpacity: Float = 1.0f,
    val hanziColorArgb: Int = 0xFFFFFFFF.toInt(),
    val pinyinColorArgb: Int = 0xFFD0BCFF.toInt(),
    val meaningColorArgb: Int = 0xFFCAC4D0.toInt(),
    val accentColorArgb: Int = 0xFFD0BCFF.toInt(),
    val showBorder: Boolean = false,
    val borderColorArgb: Int = 0xFFFFFFFF.toInt(),
    val borderWidthDp: Float = 1f,
    val borderOpacity: Float = 0.25f,
    val cornerRadiusDp: Float = 20f,
    val useAdaptiveCornerRadius: Boolean = true
)

@Serializable
data class WidgetInstanceState(
    val widgetId: Int,
    val config: WidgetConfig = WidgetConfig(),
    val currentWordId: Long? = null,
    val revealStage: Int = 0,
    val lastRotatedAt: Long = 0L,
    val recentWordIds: List<Long> = emptyList()
)

@Serializable
data class WidgetTemplate(
    val id: String,
    val name: String,
    val isBuiltin: Boolean = false,
    val config: WidgetConfig,
    val createdAt: Long = 0L
)

@Serializable
data class GlobalSettings(
    val hanziTapAction: HanziTapAction = HanziTapAction.IN_APP_DETAIL,
    val preferredWebDictionary: WebDictionary = WebDictionary.MDBG,
    val customDictionaryUrlTemplate: String = "",
    val srsPreset: SrsPreset = SrsPreset.STANDARD,
    val ttsSpeechRate: Float = 0.85f,
    val hasCompletedOnboarding: Boolean = false
)
