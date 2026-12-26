package io.github.gonnavrem.mandarinwidget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.github.gonnavrem.mandarinwidget.data.repository.MandarinRepository
import io.github.gonnavrem.mandarinwidget.ui.onboarding.OnboardingLogic
import io.github.gonnavrem.mandarinwidget.ui.onboarding.OnboardingScreen
import io.github.gonnavrem.mandarinwidget.ui.onboarding.QuickGuideSheet
import io.github.gonnavrem.mandarinwidget.ui.settings.SettingsScreen
import io.github.gonnavrem.mandarinwidget.ui.studio.WidgetStudioScreen
import io.github.gonnavrem.mandarinwidget.ui.studio.WidgetStudioViewModel
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme
import io.github.gonnavrem.mandarinwidget.ui.vocab.VocabularyScreen
import io.github.gonnavrem.mandarinwidget.widget.MandarinWidgetProvider

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STUDIO(
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Rounded.Widgets,
        unselectedIcon = Icons.Outlined.Widgets
    ),
    VOCABULARY(
        labelRes = R.string.nav_vocabulary,
        selectedIcon = Icons.AutoMirrored.Rounded.MenuBook,
        unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook
    ),
    SETTINGS(
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
}

class MainActivity : ComponentActivity() {
    private var studioViewModel: WidgetStudioViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContext = applicationContext
        val repository = (application as MandarinApplication).container.repository
        val viewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WidgetStudioViewModel(
                        repository = repository,
                        initialConfigureWidgetId = null,
                        resolveWidgetSizeDp = { widgetId ->
                            MandarinWidgetProvider.resolveActiveWidgetPortraitSize(appContext, widgetId)
                        },
                        resolvePortraitScreenSizeDp = {
                            MandarinWidgetProvider.resolvePortraitScreenSizeDp(appContext)
                        }
                    ) as T
                }
            }
        )[WidgetStudioViewModel::class.java]
        studioViewModel = viewModel

        setContent {
            MandarinWidgetTheme {
                MandarinAppShell(
                    repository = repository,
                    studioViewModel = viewModel
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        studioViewModel?.refreshActiveWidgetSize()
    }
}

@Composable
private fun MandarinAppShell(
    repository: MandarinRepository,
    studioViewModel: WidgetStudioViewModel
) {
    val settings by repository.settings.collectAsState()
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.STUDIO) }
    var showQuickGuide by rememberSaveable { mutableStateOf(false) }

    if (!settings.hasCompletedOnboarding) {
        OnboardingScreen(
            onQuickStartSelected = { option ->
                val sources = OnboardingLogic.buildQuickStartSources(option)
                studioViewModel.selectNewDraft()
                studioViewModel.updateConfig { cfg -> cfg.copy(selectedSources = sources) }
                repository.updateSettings { it.copy(hasCompletedOnboarding = true) }
                selectedTab = AppTab.STUDIO
            },
            onSkip = {
                repository.updateSettings { it.copy(hasCompletedOnboarding = true) }
                selectedTab = AppTab.STUDIO
            }
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { selectedTab = tab },
                        icon = {
                            Icon(
                                imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = stringResource(tab.labelRes)
                            )
                        },
                        label = { Text(stringResource(tab.labelRes)) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            when (selectedTab) {
                AppTab.STUDIO -> WidgetStudioScreen(
                    viewModel = studioViewModel,
                    modifier = Modifier.fillMaxSize()
                )
                AppTab.VOCABULARY -> VocabularyScreen(
                    repository = repository,
                    modifier = Modifier.fillMaxSize()
                )
                AppTab.SETTINGS -> SettingsScreen(
                    repository = repository,
                    onOpenQuickGuide = { showQuickGuide = true },
                    onReplayOnboarding = {
                        // SettingsScreen already resets hasCompletedOnboarding = false
                        selectedTab = AppTab.STUDIO
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showQuickGuide) {
        QuickGuideSheet(onDismiss = { showQuickGuide = false })
    }
}
