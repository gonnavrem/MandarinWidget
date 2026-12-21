package io.github.gonnavrem.mandarinwidget.domain.presets

import io.github.gonnavrem.mandarinwidget.domain.model.BackgroundStyle
import io.github.gonnavrem.mandarinwidget.domain.model.BuiltinListIds
import io.github.gonnavrem.mandarinwidget.domain.model.ColorSchemeMode
import io.github.gonnavrem.mandarinwidget.domain.model.DisplayMode
import io.github.gonnavrem.mandarinwidget.domain.model.HanziFont
import io.github.gonnavrem.mandarinwidget.domain.model.ManualControlStyle
import io.github.gonnavrem.mandarinwidget.domain.model.RotationMode
import io.github.gonnavrem.mandarinwidget.domain.model.ScriptMode
import io.github.gonnavrem.mandarinwidget.domain.model.SelectedListScope
import io.github.gonnavrem.mandarinwidget.domain.model.ToneColorTarget
import io.github.gonnavrem.mandarinwidget.domain.model.TonePalette
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetTemplate

object BuiltInPresets {

    const val ID_MATERIAL_YOU_MINIMAL = "preset_material_you_minimal"
    const val ID_LOCKSCREEN_TRANSLUCENT = "preset_lockscreen_translucent"
    const val ID_INK_PAPER_KAITI = "preset_ink_paper_kaiti"
    const val ID_MIDNIGHT_NEON_TONES = "preset_midnight_neon_tones"
    const val ID_STUDY_HIDDEN_MODE = "preset_study_hidden_mode"

    private val defaultHsk3Level1 = mapOf(
        BuiltinListIds.HSK3 to SelectedListScope(
            includeAll = false,
            levels = setOf("HSK 1")
        )
    )

    val all: List<WidgetTemplate> = listOf(
        WidgetTemplate(
            id = ID_MATERIAL_YOU_MINIMAL,
            name = "Material You Minimal",
            isBuiltin = true,
            config = WidgetConfig(
                name = "Material You Minimal",
                selectedSources = defaultHsk3Level1,
                scriptMode = ScriptMode.SIMPLIFIED,
                displayMode = DisplayMode.FULL_CARD,
                rotationMode = RotationMode.HYBRID,
                autoIntervalMinutes = 60,
                manualControlStyle = ManualControlStyle.REROLL_AND_KNOWN,
                respectCooldown = true,
                showTtsButton = true,
                showLevelBadge = true,
                hanziFont = HanziFont.SYSTEM_SANS,
                hanziSizeSp = 36f,
                pinyinSizeSp = 15f,
                meaningSizeSp = 13f,
                toneColorTarget = ToneColorTarget.PINYIN_ONLY,
                tonePalette = TonePalette.PLECO_CLASSIC,
                colorSchemeMode = ColorSchemeMode.MATERIAL_YOU,
                backgroundStyle = BackgroundStyle.MATERIAL_YOU_SURFACE,
                backgroundOpacity = 1.0f,
                showBorder = false,
                useAdaptiveCornerRadius = true
            )
        ),
        WidgetTemplate(
            id = ID_LOCKSCREEN_TRANSLUCENT,
            name = "Lockscreen Translucent",
            isBuiltin = true,
            config = WidgetConfig(
                name = "Lockscreen Translucent",
                selectedSources = defaultHsk3Level1,
                scriptMode = ScriptMode.SIMPLIFIED,
                displayMode = DisplayMode.FULL_CARD,
                rotationMode = RotationMode.AUTO,
                autoIntervalMinutes = 180,
                manualControlStyle = ManualControlStyle.REROLL_ONLY,
                respectCooldown = true,
                showTtsButton = false,
                showLevelBadge = false,
                hanziFont = HanziFont.SYSTEM_SANS,
                hanziSizeSp = 32f,
                pinyinSizeSp = 14f,
                meaningSizeSp = 12f,
                toneColorTarget = ToneColorTarget.NONE,
                tonePalette = TonePalette.PASTEL_SOFT,
                colorSchemeMode = ColorSchemeMode.CUSTOM,
                backgroundStyle = BackgroundStyle.SOLID,
                backgroundColorArgb = 0xFF000000.toInt(),
                backgroundOpacity = 0.25f,
                hanziColorArgb = 0xFFFFFFFF.toInt(),
                pinyinColorArgb = 0xFFE2E8F0.toInt(),
                meaningColorArgb = 0xFFCBD5E1.toInt(),
                accentColorArgb = 0xFFFFFFFF.toInt(),
                showBorder = true,
                borderColorArgb = 0xFFFFFFFF.toInt(),
                borderWidthDp = 1f,
                borderOpacity = 0.25f,
                cornerRadiusDp = 20f,
                useAdaptiveCornerRadius = false
            )
        ),
        WidgetTemplate(
            id = ID_INK_PAPER_KAITI,
            name = "Ink & Paper KaiTi",
            isBuiltin = true,
            config = WidgetConfig(
                name = "Ink & Paper KaiTi",
                selectedSources = defaultHsk3Level1,
                scriptMode = ScriptMode.SIMPLIFIED,
                displayMode = DisplayMode.FULL_CARD,
                rotationMode = RotationMode.HYBRID,
                autoIntervalMinutes = 180,
                manualControlStyle = ManualControlStyle.REROLL_AND_KNOWN,
                respectCooldown = true,
                showTtsButton = true,
                showLevelBadge = true,
                hanziFont = HanziFont.KAITI_WENKAI,
                hanziSizeSp = 40f,
                pinyinSizeSp = 15f,
                meaningSizeSp = 13f,
                toneColorTarget = ToneColorTarget.PINYIN_ONLY,
                tonePalette = TonePalette.INK_WARM,
                colorSchemeMode = ColorSchemeMode.PRESET,
                backgroundStyle = BackgroundStyle.SOLID,
                backgroundColorArgb = 0xFFF5F0E6.toInt(),
                backgroundOpacity = 1.0f,
                hanziColorArgb = 0xFF1F1B18.toInt(),
                pinyinColorArgb = 0xFF5C4B3B.toInt(),
                meaningColorArgb = 0xFF4A4036.toInt(),
                accentColorArgb = 0xFF9E2A2B.toInt(),
                showBorder = true,
                borderColorArgb = 0xFF8C7A6B.toInt(),
                borderWidthDp = 1f,
                borderOpacity = 0.35f,
                cornerRadiusDp = 18f,
                useAdaptiveCornerRadius = false
            )
        ),
        WidgetTemplate(
            id = ID_MIDNIGHT_NEON_TONES,
            name = "Midnight Neon Tones",
            isBuiltin = true,
            config = WidgetConfig(
                name = "Midnight Neon Tones",
                selectedSources = defaultHsk3Level1,
                scriptMode = ScriptMode.SIMPLIFIED,
                displayMode = DisplayMode.FULL_CARD,
                rotationMode = RotationMode.HYBRID,
                autoIntervalMinutes = 60,
                manualControlStyle = ManualControlStyle.REROLL_AND_KNOWN,
                respectCooldown = true,
                showTtsButton = true,
                showLevelBadge = true,
                hanziFont = HanziFont.SONGTI_SERIF,
                hanziSizeSp = 38f,
                pinyinSizeSp = 15f,
                meaningSizeSp = 13f,
                toneColorTarget = ToneColorTarget.BOTH,
                tonePalette = TonePalette.HIGH_CONTRAST,
                colorSchemeMode = ColorSchemeMode.PRESET,
                backgroundStyle = BackgroundStyle.GRADIENT,
                backgroundColorArgb = 0xFF0F172A.toInt(),
                backgroundGradientEndArgb = 0xFF1E1B4B.toInt(),
                gradientAngleDegrees = 135f,
                backgroundOpacity = 0.95f,
                hanziColorArgb = 0xFFF8FAFC.toInt(),
                pinyinColorArgb = 0xFFE2E8F0.toInt(),
                meaningColorArgb = 0xFFCBD5E1.toInt(),
                accentColorArgb = 0xFF38BDF8.toInt(),
                showBorder = true,
                borderColorArgb = 0xFF38BDF8.toInt(),
                borderWidthDp = 1f,
                borderOpacity = 0.3f,
                cornerRadiusDp = 22f,
                useAdaptiveCornerRadius = false
            )
        ),
        WidgetTemplate(
            id = ID_STUDY_HIDDEN_MODE,
            name = "Study Hidden Mode",
            isBuiltin = true,
            config = WidgetConfig(
                name = "Study Hidden Mode",
                selectedSources = defaultHsk3Level1,
                scriptMode = ScriptMode.SIMPLIFIED,
                displayMode = DisplayMode.HIDDEN_PROGRESSIVE,
                rotationMode = RotationMode.HYBRID,
                autoIntervalMinutes = 60,
                manualControlStyle = ManualControlStyle.REROLL_AND_KNOWN,
                respectCooldown = true,
                showTtsButton = true,
                showLevelBadge = true,
                hanziFont = HanziFont.KAITI_WENKAI,
                hanziSizeSp = 40f,
                pinyinSizeSp = 16f,
                meaningSizeSp = 13f,
                toneColorTarget = ToneColorTarget.PINYIN_ONLY,
                tonePalette = TonePalette.PASTEL_SOFT,
                colorSchemeMode = ColorSchemeMode.MATERIAL_YOU,
                backgroundStyle = BackgroundStyle.MATERIAL_YOU_SURFACE,
                backgroundOpacity = 1.0f,
                showBorder = false,
                useAdaptiveCornerRadius = true
            )
        )
    )

    fun byId(id: String): WidgetTemplate? = all.firstOrNull { it.id == id }
}
