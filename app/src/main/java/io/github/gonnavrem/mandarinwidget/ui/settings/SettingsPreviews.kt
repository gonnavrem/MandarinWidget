package io.github.gonnavrem.mandarinwidget.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.gonnavrem.mandarinwidget.domain.model.GlobalSettings
import io.github.gonnavrem.mandarinwidget.domain.model.HanziTapAction
import io.github.gonnavrem.mandarinwidget.domain.model.SrsPreset
import io.github.gonnavrem.mandarinwidget.domain.model.WebDictionary
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme

@Preview(name = "Settings — Light", showBackground = true, widthDp = 390, heightDp = 960)
@Preview(name = "Settings — Dark", showBackground = true, widthDp = 390, heightDp = 960, uiMode = 0x20)
@Composable
fun SettingsScreenPreview() {
    MandarinWidgetTheme(dynamicColor = false) {
        SettingsScreenContent(
            settings = GlobalSettings(
                hanziTapAction = HanziTapAction.IN_APP_DETAIL,
                preferredWebDictionary = WebDictionary.MDBG,
                srsPreset = SrsPreset.STANDARD,
                ttsSpeechRate = 0.85f
            ),
            plecoInstalled = true,
            masteredCount = 128,
            onCooldownCount = 34,
            favoriteCount = 22,
            customUrlDraft = "",
            onCustomUrlChange = {},
            onUpdateSettings = {},
            onTestTts = {},
            onOpenTtsSettings = {},
            onRequestResetSrs = {},
            onOpenQuickGuide = {},
            onReplayOnboarding = {},
            onOpenLicenses = {}
        )
    }
}
