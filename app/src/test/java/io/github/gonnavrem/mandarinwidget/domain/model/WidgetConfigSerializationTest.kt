package io.github.gonnavrem.mandarinwidget.domain.model

import io.github.gonnavrem.mandarinwidget.domain.presets.BuiltInPresets
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetConfigSerializationTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun selectedListScope_roundTripsCleanly() {
        val leveled = SelectedListScope(includeAll = false, levels = setOf("HSK 1", "HSK 2"))
        val flat = SelectedListScope(includeAll = true, levels = emptySet())
        val mixed = SelectedListScope(includeAll = false, levels = setOf("", "Transport"))

        assertEquals(leveled, json.decodeFromString<SelectedListScope>(json.encodeToString(leveled)))
        assertEquals(flat, json.decodeFromString<SelectedListScope>(json.encodeToString(flat)))
        assertEquals(mixed, json.decodeFromString<SelectedListScope>(json.encodeToString(mixed)))
    }

    @Test
    fun widgetConfig_roundTripsWithAllFieldsPopulated() {
        val config = WidgetConfig(
            name = "Custom Study Card",
            selectedSources = mapOf(
                BuiltinListIds.HSK2 to SelectedListScope(includeAll = false, levels = setOf("HSK 1", "HSK 2")),
                BuiltinListIds.HSK3 to SelectedListScope(includeAll = true),
                "custom_travel" to SelectedListScope(includeAll = false, levels = setOf("", "Airport"))
            ),
            scriptMode = ScriptMode.SIMPLIFIED_WITH_TRADITIONAL,
            displayMode = DisplayMode.HIDDEN_PROGRESSIVE,
            rotationMode = RotationMode.HYBRID,
            autoIntervalMinutes = 180,
            manualControlStyle = ManualControlStyle.REROLL_AND_KNOWN,
            respectCooldown = true,
            showTtsButton = true,
            showLevelBadge = true,
            hanziFont = HanziFont.BRUSH_CALLIGRAPHY,
            hanziSizeSp = 44f,
            pinyinSizeSp = 16f,
            meaningSizeSp = 14f,
            toneColorTarget = ToneColorTarget.BOTH,
            tonePalette = TonePalette.HIGH_CONTRAST,
            colorSchemeMode = ColorSchemeMode.CUSTOM,
            backgroundStyle = BackgroundStyle.GRADIENT,
            backgroundColorArgb = 0xFF102030.toInt(),
            backgroundGradientEndArgb = 0xFF304050.toInt(),
            gradientAngleDegrees = 90f,
            backgroundOpacity = 0.75f,
            hanziColorArgb = 0xFFF0F0F0.toInt(),
            pinyinColorArgb = 0xFFE0E0E0.toInt(),
            meaningColorArgb = 0xFFD0D0D0.toInt(),
            accentColorArgb = 0xFF00BCD4.toInt(),
            showBorder = true,
            borderColorArgb = 0xFFFFFFFF.toInt(),
            borderWidthDp = 1.5f,
            borderOpacity = 0.4f,
            cornerRadiusDp = 24f,
            useAdaptiveCornerRadius = false
        )

        val encoded = json.encodeToString(config)
        val decoded = json.decodeFromString<WidgetConfig>(encoded)
        assertEquals(config, decoded)
    }

    @Test
    fun globalSettings_roundTripsCleanly() {
        val settings = GlobalSettings(
            hanziTapAction = HanziTapAction.DIRECT_PLECO,
            preferredWebDictionary = WebDictionary.CUSTOM,
            customDictionaryUrlTemplate = "https://example.org/dict?q={hanzi}",
            srsPreset = SrsPreset.INTENSIVE,
            ttsSpeechRate = 1.05f,
            hasCompletedOnboarding = true
        )

        val encoded = json.encodeToString(settings)
        val decoded = json.decodeFromString<GlobalSettings>(encoded)
        assertEquals(settings, decoded)
    }

    @Test
    fun builtInPresets_hasAtLeastFiveUniqueValidPresetsAndRoundTrips() {
        val presets = BuiltInPresets.all
        assertTrue("Expected at least 5 built-in presets", presets.size >= 5)

        val ids = presets.map { it.id }
        assertEquals("All preset IDs must be unique", presets.size, ids.toSet().size)

        for (template in presets) {
            assertTrue(template.id.isNotBlank())
            assertTrue(template.name.isNotBlank())
            assertTrue(template.isBuiltin)
            assertTrue(template.config.selectedSources.isNotEmpty())
            assertTrue(template.config.backgroundOpacity in 0f..1f)

            val encoded = json.encodeToString(template)
            val decoded = json.decodeFromString<WidgetTemplate>(encoded)
            assertEquals(template, decoded)
            assertEquals(template, BuiltInPresets.byId(template.id))
        }
    }
}
