package io.github.gonnavrem.mandarinwidget.ui.studio

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.gonnavrem.mandarinwidget.R
import io.github.gonnavrem.mandarinwidget.domain.model.DisplayMode
import io.github.gonnavrem.mandarinwidget.domain.model.ManualControlStyle
import io.github.gonnavrem.mandarinwidget.domain.model.ToneColorTarget
import io.github.gonnavrem.mandarinwidget.domain.model.VocabWord
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetBreakpoint
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.pinyin.PinyinUtils
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridCalibration
import io.github.gonnavrem.mandarinwidget.widget.LauncherGridEstimator
import io.github.gonnavrem.mandarinwidget.widget.ResolvedWidgetSizeDp
import io.github.gonnavrem.mandarinwidget.widget.WidgetInteractionLogic
import io.github.gonnavrem.mandarinwidget.widget.render.HanziBitmapRenderer
import io.github.gonnavrem.mandarinwidget.widget.render.ResolvedWidgetColors
import io.github.gonnavrem.mandarinwidget.widget.render.WidgetSurfaceRenderer
import kotlin.math.roundToInt

enum class PreviewBackdrop {
    LIGHT_HOME,
    DARK_HOME,
    LOCK_SCREEN
}

@Composable
fun WidgetPreviewCanvas(
    config: WidgetConfig,
    word: VocabWord?,
    revealStage: Int,
    gridPreset: GridPreset,
    backdrop: PreviewBackdrop,
    onBackdropChange: (PreviewBackdrop) -> Unit,
    onGridPresetChange: (GridPreset) -> Unit,
    onCardTap: () -> Unit,
    onReroll: () -> Unit,
    onMarkKnown: () -> Unit,
    onSpeakTts: () -> Unit,
    modifier: Modifier = Modifier,
    activeWidgetActualSizeDp: ResolvedWidgetSizeDp? = null,
    useActualWidgetSize: Boolean = false,
    launcherCalibration: LauncherGridCalibration? = null,
    onUseActualWidgetSize: () -> Unit = {}
) {
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val (portraitScreenWidthDp, portraitScreenHeightDp) = remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp
    ) {
        LauncherGridEstimator.resolvePortraitScreenDimensions(
            rawScreenWidthDp = configuration.screenWidthDp.toFloat(),
            rawScreenHeightDp = configuration.screenHeightDp.toFloat()
        )
    }

    val presetSizes = remember(launcherCalibration, portraitScreenWidthDp, portraitScreenHeightDp) {
        LauncherGridEstimator.estimateAllPresets(
            calibration = launcherCalibration,
            screenWidthDp = portraitScreenWidthDp,
            screenHeightDp = portraitScreenHeightDp
        )
    }

    val showingActualSize = useActualWidgetSize && activeWidgetActualSizeDp != null
    val targetSize = remember(useActualWidgetSize, activeWidgetActualSizeDp, gridPreset, presetSizes) {
        StudioPreviewSizeLogic.resolvePreviewDimensions(
            useActualWidgetSize = useActualWidgetSize,
            activeWidgetActualSizeDp = activeWidgetActualSizeDp,
            gridPreset = gridPreset,
            presetSizes = presetSizes
        )
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragWidthDp by remember { mutableFloatStateOf(targetSize.widthDp) }
    var dragHeightDp by remember { mutableFloatStateOf(targetSize.heightDp) }

    val activeWidthDp = if (isDragging) dragWidthDp else targetSize.widthDp
    val activeHeightDp = if (isDragging) dragHeightDp else targetSize.heightDp
    val activeBreakpoint = WidgetInteractionLogic.resolveBreakpoint(activeWidthDp, activeHeightDp)
    val snappedPreset = if (isDragging) {
        GridSnapCalculator.snapToNearest(activeWidthDp, activeHeightDp, presetSizes)
    } else {
        gridPreset
    }

    val currentTargetSize by rememberUpdatedState(targetSize)
    val currentPresetSizes by rememberUpdatedState(presetSizes)
    val currentOnGridPresetChange by rememberUpdatedState(onGridPresetChange)

    val backdropBrush = when (backdrop) {
        PreviewBackdrop.LIGHT_HOME -> Brush.linearGradient(
            colors = listOf(Color(0xFFDCEEFB), Color(0xFFF3E5F5), Color(0xFFFFF3E0))
        )
        PreviewBackdrop.DARK_HOME -> Brush.linearGradient(
            colors = listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF312E81))
        )
        PreviewBackdrop.LOCK_SCREEN -> Brush.verticalGradient(
            colors = listOf(Color(0xFF0B1020), Color(0xFF16213E), Color(0xFF0F172A))
        )
    }
    val forceDarkMode = backdrop != PreviewBackdrop.LIGHT_HOME

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            PreviewBackdrop.entries.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = backdrop == item,
                    onClick = { onBackdropChange(item) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = PreviewBackdrop.entries.size
                    ),
                    label = {
                        Text(
                            text = when (item) {
                                PreviewBackdrop.LIGHT_HOME -> stringResource(R.string.studio_backdrop_light_home)
                                PreviewBackdrop.DARK_HOME -> stringResource(R.string.studio_backdrop_dark_home)
                                PreviewBackdrop.LOCK_SCREEN -> stringResource(R.string.studio_backdrop_lock_screen)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(backdropBrush)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (backdrop == PreviewBackdrop.LOCK_SCREEN) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "09:41",
                            color = Color.White.copy(alpha = 0.88f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Light
                        )
                    }
                }

                // Live size & breakpoint badge
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (forceDarkMode) {
                        Color.Black.copy(alpha = 0.45f)
                    } else {
                        Color.White.copy(alpha = 0.72f)
                    }
                ) {
                    val badgeText = if (!isDragging && showingActualSize) {
                        stringResource(
                            R.string.studio_size_badge_actual,
                            breakpointLabel(activeBreakpoint),
                            activeWidthDp.roundToInt(),
                            activeHeightDp.roundToInt()
                        )
                    } else {
                        stringResource(
                            R.string.studio_size_badge,
                            snappedPreset.label,
                            breakpointLabel(activeBreakpoint),
                            activeWidthDp.roundToInt(),
                            activeHeightDp.roundToInt()
                        )
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (forceDarkMode) Color.White else Color(0xFF1E293B),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                // Resizable widget preview frame + edge/corner drag handles (Guard 4: scaled to fit width)
                val resizeHandleCd = stringResource(R.string.studio_cd_resize_handle)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val maxRenderWidthDp = LauncherGridEstimator.computeMaxPreviewRenderWidthDp(maxWidth.value)
                    val visualScale = LauncherGridEstimator.computePreviewVisualScale(
                        activeWidthDp = activeWidthDp,
                        maxRenderWidthDp = maxRenderWidthDp
                    )
                    val currentVisualScale by rememberUpdatedState(visualScale)
                    val scaledWidthDp = activeWidthDp * visualScale
                    val scaledHeightDp = activeHeightDp * visualScale

                    Box(
                        modifier = Modifier
                            .width(scaledWidthDp.dp + 18.dp)
                            .height(scaledHeightDp.dp + 18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .size(scaledWidthDp.dp, scaledHeightDp.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                    .size(activeWidthDp.dp, activeHeightDp.dp)
                                    .graphicsLayer {
                                        scaleX = visualScale
                                        scaleY = visualScale
                                        transformOrigin = TransformOrigin(0f, 0f)
                                    }
                            ) {
                                WidgetSurfacePreviewCard(
                                    config = config,
                                    word = word,
                                    revealStage = revealStage,
                                    widthDp = activeWidthDp,
                                    heightDp = activeHeightDp,
                                    breakpoint = activeBreakpoint,
                                    forceDarkMode = forceDarkMode,
                                    onCardTap = onCardTap,
                                    onReroll = onReroll,
                                    onMarkKnown = onMarkKnown,
                                    onSpeakTts = onSpeakTts,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Right-edge width drag handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(18.dp)
                                .height((scaledHeightDp * 0.45f).coerceIn(28f, 64f).dp)
                                .semantics { contentDescription = resizeHandleCd }
                                .pointerInput(density) {
                                    detectDragGestures(
                                        onDragStart = {
                                            isDragging = true
                                            dragWidthDp = currentTargetSize.widthDp
                                            dragHeightDp = currentTargetSize.heightDp
                                        },
                                        onDragEnd = {
                                            val snapped = GridSnapCalculator.snapToNearest(
                                                dragWidthDp,
                                                dragHeightDp,
                                                currentPresetSizes
                                            )
                                            isDragging = false
                                            currentOnGridPresetChange(snapped)
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val scale = currentVisualScale.coerceAtLeast(0.1f)
                                            val deltaW = dragAmount.x / (density.density * scale)
                                            val (clampedW, clampedH) = GridSnapCalculator.clampSize(
                                                dragWidthDp + deltaW,
                                                dragHeightDp,
                                                currentPresetSizes
                                            )
                                            dragWidthDp = clampedW
                                            dragHeightDp = clampedH
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (forceDarkMode) Color.White.copy(alpha = 0.7f)
                                        else Color(0xFF334155).copy(alpha = 0.65f)
                                    )
                            )
                        }

                        // Bottom-edge height drag handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .width((scaledWidthDp * 0.35f).coerceIn(32f, 72f).dp)
                                .height(18.dp)
                                .semantics { contentDescription = resizeHandleCd }
                                .pointerInput(density) {
                                    detectDragGestures(
                                        onDragStart = {
                                            isDragging = true
                                            dragWidthDp = currentTargetSize.widthDp
                                            dragHeightDp = currentTargetSize.heightDp
                                        },
                                        onDragEnd = {
                                            val snapped = GridSnapCalculator.snapToNearest(
                                                dragWidthDp,
                                                dragHeightDp,
                                                currentPresetSizes
                                            )
                                            isDragging = false
                                            currentOnGridPresetChange(snapped)
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val scale = currentVisualScale.coerceAtLeast(0.1f)
                                            val deltaH = dragAmount.y / (density.density * scale)
                                            val (clampedW, clampedH) = GridSnapCalculator.clampSize(
                                                dragWidthDp,
                                                dragHeightDp + deltaH,
                                                currentPresetSizes
                                            )
                                            dragWidthDp = clampedW
                                            dragHeightDp = clampedH
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (forceDarkMode) Color.White.copy(alpha = 0.7f)
                                        else Color(0xFF334155).copy(alpha = 0.65f)
                                    )
                            )
                        }

                        // Bottom-right corner 2D drag handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(20.dp)
                                .semantics { contentDescription = resizeHandleCd }
                                .pointerInput(density) {
                                    detectDragGestures(
                                        onDragStart = {
                                            isDragging = true
                                            dragWidthDp = currentTargetSize.widthDp
                                            dragHeightDp = currentTargetSize.heightDp
                                        },
                                        onDragEnd = {
                                            val snapped = GridSnapCalculator.snapToNearest(
                                                dragWidthDp,
                                                dragHeightDp,
                                                currentPresetSizes
                                            )
                                            isDragging = false
                                            currentOnGridPresetChange(snapped)
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val scale = currentVisualScale.coerceAtLeast(0.1f)
                                            val deltaW = dragAmount.x / (density.density * scale)
                                            val deltaH = dragAmount.y / (density.density * scale)
                                            val (clampedW, clampedH) = GridSnapCalculator.clampSize(
                                                dragWidthDp + deltaW,
                                                dragHeightDp + deltaH,
                                                currentPresetSizes
                                            )
                                            dragWidthDp = clampedW
                                            dragHeightDp = clampedH
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .border(1.5.dp, Color.White, CircleShape)
                            )
                        }
                    }
                }

                // Two centered, non-overflowing rows of grid presets (optional Actual pill + strips row / cards row)
                val stripPresets = remember { GridPreset.entries.filter { it.rows == 1 } }
                val cardPresets = remember { GridPreset.entries.filter { it.rows > 1 } }
                val selectedPresetForHighlight = if (showingActualSize && !isDragging) null else gridPreset
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GridPresetPillRow(
                        presets = stripPresets,
                        selected = selectedPresetForHighlight,
                        forceDarkMode = forceDarkMode,
                        onSelect = onGridPresetChange,
                        showActualPill = activeWidgetActualSizeDp != null,
                        actualPillSelected = showingActualSize && !isDragging,
                        onSelectActual = onUseActualWidgetSize
                    )
                    GridPresetPillRow(
                        presets = cardPresets,
                        selected = selectedPresetForHighlight,
                        forceDarkMode = forceDarkMode,
                        onSelect = onGridPresetChange
                    )
                }
            }
        }
    }
}

@Composable
internal fun WidgetSurfacePreviewCard(
    config: WidgetConfig,
    word: VocabWord?,
    revealStage: Int,
    widthDp: Float,
    heightDp: Float,
    breakpoint: WidgetBreakpoint,
    forceDarkMode: Boolean,
    onCardTap: () -> Unit,
    onReroll: () -> Unit,
    onMarkKnown: () -> Unit,
    onSpeakTts: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val widthPx = (widthDp * density).roundToInt().coerceAtLeast(1)
    val heightPx = (heightDp * density).roundToInt().coerceAtLeast(1)

    val resolvedColors = remember(config, forceDarkMode) {
        WidgetSurfaceRenderer.resolveColors(context, config, forceDarkMode = forceDarkMode)
    }

    val backgroundBitmap = remember(config, widthPx, heightPx, forceDarkMode) {
        WidgetSurfaceRenderer.renderBackgroundBitmap(
            context = context,
            config = config,
            widthPx = widthPx,
            heightPx = heightPx,
            forceDarkMode = forceDarkMode
        ).asImageBitmap()
    }

    val metrics = WidgetInteractionLogic.resolveLayoutMetrics(
        breakpoint = breakpoint,
        widthDp = widthDp,
        heightDp = heightDp,
        config = config,
        revealStage = revealStage
    )
    val hanziMaxWDp = metrics.hanziMaxWidthDp
    val hanziMaxHDp = metrics.hanziMaxHeightDp
    val baseHanziScale = metrics.baseHanziScale
    val hanziBoost = WidgetInteractionLogic.hanziScaleBoost(
        config.displayMode,
        revealStage,
        breakpoint
    )

    val hanziBitmap = remember(word, config, resolvedColors, breakpoint, revealStage, density, hanziMaxWDp, hanziMaxHDp) {
        if (word == null) {
            null
        } else {
            val primaryHanzi = WidgetInteractionLogic.primaryHanziText(word, config.scriptMode)
            HanziBitmapRenderer.renderHanziBitmap(
                context = context,
                hanzi = primaryHanzi,
                pinyin = word.pinyin,
                config = config,
                resolvedColors = resolvedColors,
                maxWidthPx = (hanziMaxWDp * density).roundToInt(),
                maxHeightPx = (hanziMaxHDp * density).roundToInt(),
                scaleMultiplier = baseHanziScale * hanziBoost
            ).asImageBitmap()
        }
    }

    val showReroll = config.manualControlStyle != ManualControlStyle.NONE
    val showKnown = config.manualControlStyle == ManualControlStyle.REROLL_AND_KNOWN
    val showSpeak = config.showTtsButton && word != null
    val iconTint = Color(WidgetSurfaceRenderer.applyAlpha(resolvedColors.accentColorArgb, 0.9f))

    val showPinyin = word != null &&
        WidgetInteractionLogic.isPinyinVisible(config.displayMode, revealStage) &&
        word.pinyin.isNotBlank()
    val showMeaning = word != null &&
        WidgetInteractionLogic.isMeaningVisible(config.displayMode, revealStage) &&
        word.primaryMeaning.isNotBlank()
    val showHint = word != null &&
        WidgetInteractionLogic.shouldShowRevealHint(config.displayMode, revealStage)

    val pinyinSp = metrics.pinyinSizeSp
    val meaningSp = metrics.meaningSizeSp

    Box(modifier = modifier) {
        Image(
            bitmap = backgroundBitmap,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )

        if (word == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.widget_empty_pool),
                    color = Color(resolvedColors.meaningColorArgb),
                    fontSize = meaningSp.sp,
                    textAlign = TextAlign.Center
                )
            }
            return@Box
        }

        when (breakpoint) {
            WidgetBreakpoint.COMPACT -> {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onCardTap),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterVertically)
                    ) {
                        if (hanziBitmap != null) {
                            Image(
                                bitmap = hanziBitmap,
                                contentDescription = stringResource(R.string.widget_cd_hanzi),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.heightIn(max = 28.dp)
                            )
                        }
                        if (showPinyin) {
                            PinyinPreviewText(
                                pinyin = word.pinyin,
                                config = config,
                                resolvedColors = resolvedColors,
                                fontSizeSp = pinyinSp,
                                maxLines = 1,
                                lineHeightSp = pinyinSp + 0.5f
                            )
                        }
                        if (showMeaning) {
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = word.primaryMeaning,
                                color = Color(resolvedColors.meaningColorArgb),
                                style = TextStyle(
                                    fontSize = meaningSp.sp,
                                    lineHeight = (meaningSp + 0.5f).sp,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (showHint) {
                            RevealHintPreviewRow(
                                displayMode = config.displayMode,
                                revealStage = revealStage,
                                resolvedColors = resolvedColors
                            )
                        }
                    }

                    if (showReroll || showKnown || showSpeak) {
                        Column(
                            modifier = Modifier.fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (showSpeak) {
                                PreviewActionIcon(
                                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.widget_cd_speak),
                                    tint = iconTint,
                                    sizeDp = 16f,
                                    paddingDp = 2f,
                                    onClick = onSpeakTts
                                )
                            }
                            if (showReroll) {
                                PreviewActionIcon(
                                    icon = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.widget_cd_reroll),
                                    tint = iconTint,
                                    sizeDp = 16f,
                                    paddingDp = 2f,
                                    onClick = onReroll
                                )
                            }
                            if (showKnown) {
                                PreviewActionIcon(
                                    icon = Icons.Rounded.Check,
                                    contentDescription = stringResource(R.string.widget_cd_known),
                                    tint = iconTint,
                                    sizeDp = 16f,
                                    paddingDp = 2f,
                                    onClick = onMarkKnown
                                )
                            }
                        }
                    }
                }
            }

            WidgetBreakpoint.WIDE_STRIP -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(onClick = onCardTap),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(hanziMaxWDp.dp)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hanziBitmap != null) {
                                    Image(
                                        bitmap = hanziBitmap,
                                        contentDescription = stringResource(R.string.widget_cd_hanzi),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.heightIn(max = 40.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterVertically)
                            ) {
                                if (showPinyin) {
                                    PinyinPreviewText(
                                        pinyin = word.pinyin,
                                        config = config,
                                        resolvedColors = resolvedColors,
                                        fontSizeSp = pinyinSp,
                                        maxLines = 1,
                                        textAlign = TextAlign.Start,
                                        lineHeightSp = pinyinSp + 1f
                                    )
                                }
                                if (showMeaning) {
                                    Spacer(modifier = Modifier.height(1.dp))
                                    Text(
                                        text = word.primaryMeaning,
                                        color = Color(resolvedColors.meaningColorArgb),
                                        style = TextStyle(
                                            fontSize = meaningSp.sp,
                                            lineHeight = (meaningSp + 0.5f).sp,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (showHint) {
                                    RevealHintPreviewRow(
                                        displayMode = config.displayMode,
                                        revealStage = revealStage,
                                        resolvedColors = resolvedColors
                                    )
                                }
                            }
                        }

                        if (showReroll || showKnown || showSpeak) {
                            Column(
                                modifier = Modifier.fillMaxHeight(),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (showSpeak) {
                                    PreviewActionIcon(
                                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = stringResource(R.string.widget_cd_speak),
                                        tint = iconTint,
                                        sizeDp = 16f,
                                        paddingDp = 2f,
                                        onClick = onSpeakTts
                                    )
                                }
                                if (showReroll) {
                                    PreviewActionIcon(
                                        icon = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.widget_cd_reroll),
                                        tint = iconTint,
                                        sizeDp = 16f,
                                        paddingDp = 2f,
                                        onClick = onReroll
                                    )
                                }
                                if (showKnown) {
                                    PreviewActionIcon(
                                        icon = Icons.Rounded.Check,
                                        contentDescription = stringResource(R.string.widget_cd_known),
                                        tint = iconTint,
                                        sizeDp = 16f,
                                        paddingDp = 2f,
                                        onClick = onMarkKnown
                                    )
                                }
                            }
                        }
                    }

                    // Top-left corner level badge & optional traditional form, vertically centered with the TTS icon
                    val secondaryTrad = WidgetInteractionLogic.secondaryTraditionalText(word, config.scriptMode)
                    if ((config.showLevelBadge && word.level.isNotBlank()) || secondaryTrad != null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 14.dp, top = 8.dp)
                                .height(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (config.showLevelBadge && word.level.isNotBlank()) {
                                LevelBadgePreview(
                                    level = word.level,
                                    resolvedColors = resolvedColors,
                                    fontSizeSp = metrics.badgeSizeSp
                                )
                            }
                            if (secondaryTrad != null) {
                                Text(
                                    text = secondaryTrad,
                                    color = Color(resolvedColors.meaningColorArgb),
                                    style = TextStyle(
                                        fontSize = 9.sp,
                                        lineHeight = 10.sp,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            WidgetBreakpoint.SQUARE -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Top row kept separate on narrow 2x2 cards so long words stay clear of corners
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (config.showLevelBadge && word.level.isNotBlank()) {
                                LevelBadgePreview(
                                    level = word.level,
                                    resolvedColors = resolvedColors,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            val secondaryTrad = WidgetInteractionLogic.secondaryTraditionalText(word, config.scriptMode)
                            if (secondaryTrad != null) {
                                Text(
                                    text = secondaryTrad,
                                    color = Color(resolvedColors.meaningColorArgb),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (showSpeak) {
                            PreviewActionIcon(
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.widget_cd_speak),
                                tint = iconTint,
                                sizeDp = 16f,
                                onClick = onSpeakTts
                            )
                        }
                    }

                    // Center tappable word content
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .animateContentSize()
                            .clickable(onClick = onCardTap),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (hanziBitmap != null) {
                            Image(
                                bitmap = hanziBitmap,
                                contentDescription = stringResource(R.string.widget_cd_hanzi),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.heightIn(max = hanziMaxHDp.dp)
                            )
                        }
                        if (showPinyin) {
                            Spacer(modifier = Modifier.height(2.dp))
                            PinyinPreviewText(
                                pinyin = word.pinyin,
                                config = config,
                                resolvedColors = resolvedColors,
                                fontSizeSp = pinyinSp,
                                maxLines = 1
                            )
                        }
                        if (showMeaning) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = word.primaryMeaning,
                                color = Color(resolvedColors.meaningColorArgb),
                                style = TextStyle(
                                    fontSize = meaningSp.sp,
                                    lineHeight = (meaningSp + 0.5f).sp,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (showHint) {
                            Spacer(modifier = Modifier.height(3.dp))
                            RevealHintPreviewRow(
                                displayMode = config.displayMode,
                                revealStage = revealStage,
                                resolvedColors = resolvedColors
                            )
                        }
                    }

                    // Bottom action bar
                    if (showReroll || showKnown) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showReroll) {
                                PreviewActionIcon(
                                    icon = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.widget_cd_reroll),
                                    tint = iconTint,
                                    sizeDp = 18f,
                                    onClick = onReroll
                                )
                            }
                            if (showKnown) {
                                PreviewActionIcon(
                                    icon = Icons.Rounded.Check,
                                    contentDescription = stringResource(R.string.widget_cd_known),
                                    tint = iconTint,
                                    sizeDp = 18f,
                                    onClick = onMarkKnown
                                )
                            }
                        }
                    }
                }
            }

            WidgetBreakpoint.EXPANDED_CARD -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Wide card: overlay top-left level & top-right TTS over the centered word block
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp)
                                .animateContentSize()
                                .clickable(onClick = onCardTap),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (hanziBitmap != null) {
                                Image(
                                    bitmap = hanziBitmap,
                                    contentDescription = stringResource(R.string.widget_cd_hanzi),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.heightIn(max = hanziMaxHDp.dp)
                                )
                            }
                            if (showPinyin) {
                                Spacer(modifier = Modifier.height(3.dp))
                                PinyinPreviewText(
                                    pinyin = word.pinyin,
                                    config = config,
                                    resolvedColors = resolvedColors,
                                    fontSizeSp = pinyinSp,
                                    maxLines = 1
                                )
                            }
                            if (showMeaning) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = word.primaryMeaning,
                                    color = Color(resolvedColors.meaningColorArgb),
                                    style = TextStyle(
                                        fontSize = meaningSp.sp,
                                        lineHeight = (meaningSp + 0.5f).sp,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = metrics.meaningMaxLines,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (showHint) {
                                Spacer(modifier = Modifier.height(4.dp))
                                RevealHintPreviewRow(
                                    displayMode = config.displayMode,
                                    revealStage = revealStage,
                                    resolvedColors = resolvedColors
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 6.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (config.showLevelBadge && word.level.isNotBlank()) {
                                    LevelBadgePreview(
                                        level = word.level,
                                        resolvedColors = resolvedColors,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                val secondaryTrad = WidgetInteractionLogic.secondaryTraditionalText(word, config.scriptMode)
                                if (secondaryTrad != null) {
                                    Text(
                                        text = secondaryTrad,
                                        color = Color(resolvedColors.meaningColorArgb),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (showSpeak) {
                                PreviewActionIcon(
                                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.widget_cd_speak),
                                    tint = iconTint,
                                    sizeDp = 17f,
                                    onClick = onSpeakTts
                                )
                            }
                        }
                    }

                    // Bottom action bar
                    if (showReroll || showKnown) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showReroll) {
                                PreviewActionIcon(
                                    icon = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.widget_cd_reroll),
                                    tint = iconTint,
                                    sizeDp = 18f,
                                    onClick = onReroll
                                )
                            }
                            if (showKnown) {
                                PreviewActionIcon(
                                    icon = Icons.Rounded.Check,
                                    contentDescription = stringResource(R.string.widget_cd_known),
                                    tint = iconTint,
                                    sizeDp = 18f,
                                    onClick = onMarkKnown
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridPresetPillRow(
    presets: List<GridPreset>,
    selected: GridPreset?,
    forceDarkMode: Boolean,
    onSelect: (GridPreset) -> Unit,
    showActualPill: Boolean = false,
    actualPillSelected: Boolean = false,
    onSelectActual: () -> Unit = {}
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showActualPill) {
            SizeSelectorPill(
                label = stringResource(R.string.studio_size_actual_pill),
                isSelected = actualPillSelected,
                forceDarkMode = forceDarkMode,
                onClick = onSelectActual
            )
        }
        presets.forEach { preset ->
            SizeSelectorPill(
                label = preset.label,
                isSelected = preset == selected,
                forceDarkMode = forceDarkMode,
                onClick = { onSelect(preset) }
            )
        }
    }
}

@Composable
private fun SizeSelectorPill(
    label: String,
    isSelected: Boolean,
    forceDarkMode: Boolean,
    onClick: () -> Unit
) {
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        forceDarkMode -> Color.White.copy(alpha = 0.08f)
        else -> Color.White.copy(alpha = 0.65f)
    }
    val contentColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        forceDarkMode -> Color.White.copy(alpha = 0.85f)
        else -> Color(0xFF1E293B)
    }
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        forceDarkMode -> Color.White.copy(alpha = 0.18f)
        else -> Color(0xFF94A3B8).copy(alpha = 0.45f)
    }
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun LevelBadgePreview(
    level: String,
    resolvedColors: ResolvedWidgetColors,
    modifier: Modifier = Modifier,
    fontSizeSp: Float = 10f
) {
    Text(
        text = level,
        color = Color(WidgetSurfaceRenderer.applyAlpha(resolvedColors.accentColorArgb, 0.85f)),
        style = TextStyle(
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 1f).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun PinyinPreviewText(
    pinyin: String,
    config: WidgetConfig,
    resolvedColors: ResolvedWidgetColors,
    fontSizeSp: Float,
    maxLines: Int,
    textAlign: TextAlign = TextAlign.Center,
    lineHeightSp: Float = fontSizeSp + 2f
) {
    val colorizePinyin = config.toneColorTarget == ToneColorTarget.PINYIN_ONLY ||
        config.toneColorTarget == ToneColorTarget.BOTH

    if (colorizePinyin) {
        val annotated: AnnotatedString = remember(pinyin, config.tonePalette) {
            buildAnnotatedString {
                append(pinyin)
                for (span in PinyinUtils.computeToneSpans(pinyin, config.tonePalette)) {
                    addStyle(
                        style = SpanStyle(color = Color(span.colorArgb)),
                        start = span.start.coerceIn(0, pinyin.length),
                        end = span.end.coerceIn(0, pinyin.length)
                    )
                }
            }
        }
        Text(
            text = annotated,
            style = TextStyle(
                fontSize = fontSizeSp.sp,
                lineHeight = lineHeightSp.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign
        )
    } else {
        Text(
            text = pinyin,
            color = Color(resolvedColors.pinyinColorArgb),
            style = TextStyle(
                fontSize = fontSizeSp.sp,
                lineHeight = lineHeightSp.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign
        )
    }
}

@Composable
private fun RevealHintPreviewRow(
    displayMode: DisplayMode,
    revealStage: Int,
    resolvedColors: ResolvedWidgetColors
) {
    val hintRes = when (displayMode) {
        DisplayMode.HIDDEN_PROGRESSIVE -> {
            if (revealStage <= 0) R.string.widget_reveal_hint_pinyin
            else R.string.widget_reveal_hint_meaning
        }
        DisplayMode.HIDDEN_ALL_AT_ONCE,
        DisplayMode.FULL_CARD -> R.string.widget_reveal_hint_all
    }
    val tint = Color(WidgetSurfaceRenderer.applyAlpha(resolvedColors.meaningColorArgb, 0.75f))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Visibility,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = stringResource(hintRes),
            color = tint,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PreviewActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    sizeDp: Float,
    paddingDp: Float = 3f,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size((sizeDp + paddingDp * 2f).dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(sizeDp.dp)
        )
    }
}

@Composable
private fun breakpointLabel(breakpoint: WidgetBreakpoint): String {
    return when (breakpoint) {
        WidgetBreakpoint.COMPACT -> stringResource(R.string.studio_breakpoint_compact)
        WidgetBreakpoint.WIDE_STRIP -> stringResource(R.string.studio_breakpoint_wide_strip)
        WidgetBreakpoint.SQUARE -> stringResource(R.string.studio_breakpoint_square)
        WidgetBreakpoint.EXPANDED_CARD -> stringResource(R.string.studio_breakpoint_expanded)
    }
}
