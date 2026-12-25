package io.github.gonnavrem.mandarinwidget.ui.studio

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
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
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var isDragging by remember { mutableStateOf(false) }
    var dragWidthDp by remember(gridPreset) { mutableFloatStateOf(gridPreset.widthDp) }
    var dragHeightDp by remember(gridPreset) { mutableFloatStateOf(gridPreset.heightDp) }

    val activeWidthDp = if (isDragging) dragWidthDp else gridPreset.widthDp
    val activeHeightDp = if (isDragging) dragHeightDp else gridPreset.heightDp
    val activeBreakpoint = WidgetInteractionLogic.resolveBreakpoint(activeWidthDp, activeHeightDp)
    val snappedPreset = if (isDragging) {
        GridSnapCalculator.snapToNearest(activeWidthDp, activeHeightDp)
    } else {
        gridPreset
    }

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
                    Text(
                        text = stringResource(
                            R.string.studio_size_badge,
                            snappedPreset.label,
                            breakpointLabel(activeBreakpoint),
                            activeWidthDp.roundToInt(),
                            activeHeightDp.roundToInt()
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (forceDarkMode) Color.White else Color(0xFF1E293B),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                // Resizable widget preview frame + edge/corner drag handles
                val resizeHandleCd = stringResource(R.string.studio_cd_resize_handle)
                Box(
                    modifier = Modifier.padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(activeWidthDp.dp + 18.dp)
                            .height(activeHeightDp.dp + 18.dp)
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
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .width(activeWidthDp.dp)
                                .height(activeHeightDp.dp)
                        )

                        // Right-edge width drag handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(18.dp)
                                .height((activeHeightDp * 0.45f).coerceIn(28f, 64f).dp)
                                .semantics { contentDescription = resizeHandleCd }
                                .pointerInput(gridPreset, density) {
                                    detectDragGestures(
                                        onDragStart = {
                                            isDragging = true
                                            dragWidthDp = gridPreset.widthDp
                                            dragHeightDp = gridPreset.heightDp
                                        },
                                        onDragEnd = {
                                            val snapped = GridSnapCalculator.snapToNearest(dragWidthDp, dragHeightDp)
                                            isDragging = false
                                            onGridPresetChange(snapped)
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val deltaW = dragAmount.x / density.density
                                            val (clampedW, clampedH) = GridSnapCalculator.clampSize(
                                                dragWidthDp + deltaW,
                                                dragHeightDp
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
                                .width((activeWidthDp * 0.35f).coerceIn(32f, 72f).dp)
                                .height(18.dp)
                                .semantics { contentDescription = resizeHandleCd }
                                .pointerInput(gridPreset, density) {
                                    detectDragGestures(
                                        onDragStart = {
                                            isDragging = true
                                            dragWidthDp = gridPreset.widthDp
                                            dragHeightDp = gridPreset.heightDp
                                        },
                                        onDragEnd = {
                                            val snapped = GridSnapCalculator.snapToNearest(dragWidthDp, dragHeightDp)
                                            isDragging = false
                                            onGridPresetChange(snapped)
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val deltaH = dragAmount.y / density.density
                                            val (clampedW, clampedH) = GridSnapCalculator.clampSize(
                                                dragWidthDp,
                                                dragHeightDp + deltaH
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
                                .pointerInput(gridPreset, density) {
                                    detectDragGestures(
                                        onDragStart = {
                                            isDragging = true
                                            dragWidthDp = gridPreset.widthDp
                                            dragHeightDp = gridPreset.heightDp
                                        },
                                        onDragEnd = {
                                            val snapped = GridSnapCalculator.snapToNearest(dragWidthDp, dragHeightDp)
                                            isDragging = false
                                            onGridPresetChange(snapped)
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val deltaW = dragAmount.x / density.density
                                            val deltaH = dragAmount.y / density.density
                                            val (clampedW, clampedH) = GridSnapCalculator.clampSize(
                                                dragWidthDp + deltaW,
                                                dragHeightDp + deltaH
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

                // Two centered, non-overflowing rows of grid presets (strips row + cards row)
                val stripPresets = remember { GridPreset.entries.filter { it.rows == 1 } }
                val cardPresets = remember { GridPreset.entries.filter { it.rows > 1 } }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GridPresetPillRow(
                        presets = stripPresets,
                        selected = gridPreset,
                        forceDarkMode = forceDarkMode,
                        onSelect = onGridPresetChange
                    )
                    GridPresetPillRow(
                        presets = cardPresets,
                        selected = gridPreset,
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

    val (hanziMaxWDp, hanziMaxHDp, baseHanziScale) = when (breakpoint) {
        WidgetBreakpoint.COMPACT -> Triple(112f, 34f, 0.76f)
        WidgetBreakpoint.WIDE_STRIP -> Triple(112f, 44f, 0.86f)
        WidgetBreakpoint.SQUARE -> Triple(156f, 58f, 0.96f)
        WidgetBreakpoint.EXPANDED_CARD -> Triple(264f, 84f, 1.08f)
    }
    val hanziBoost = WidgetInteractionLogic.hanziScaleBoost(
        config.displayMode,
        revealStage,
        breakpoint
    )
    val isHiddenStageZero = config.displayMode != DisplayMode.FULL_CARD && revealStage <= 0

    val hanziBitmap = remember(word, config, resolvedColors, breakpoint, revealStage, density) {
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

    val (pinyinSp, meaningSp) = when (breakpoint) {
        WidgetBreakpoint.COMPACT -> Pair(
            config.pinyinSizeSp.coerceIn(10f, 14f),
            config.meaningSizeSp.coerceIn(9f, 12f)
        )
        WidgetBreakpoint.WIDE_STRIP -> Pair(
            config.pinyinSizeSp.coerceIn(11f, 16f),
            config.meaningSizeSp.coerceIn(10f, 14f)
        )
        WidgetBreakpoint.SQUARE -> Pair(
            config.pinyinSizeSp.coerceIn(12f, 18f),
            config.meaningSizeSp.coerceIn(11f, 15f)
        )
        WidgetBreakpoint.EXPANDED_CARD -> Pair(
            config.pinyinSizeSp.coerceIn(13f, 22f),
            config.meaningSizeSp.coerceIn(11f, 18f)
        )
    }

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
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onCardTap),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (hanziBitmap != null) {
                            Image(
                                bitmap = hanziBitmap,
                                contentDescription = stringResource(R.string.widget_cd_hanzi),
                                modifier = Modifier.height(30.dp)
                            )
                        }
                        if (showPinyin) {
                            PinyinPreviewText(
                                pinyin = word.pinyin,
                                config = config,
                                resolvedColors = resolvedColors,
                                fontSizeSp = pinyinSp,
                                maxLines = 1
                            )
                        }
                        if (showMeaning) {
                            Text(
                                text = word.primaryMeaning,
                                color = Color(resolvedColors.meaningColorArgb),
                                fontSize = meaningSp.sp,
                                maxLines = 1,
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
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (showSpeak) {
                                PreviewActionIcon(
                                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.widget_cd_speak),
                                    tint = iconTint,
                                    sizeDp = 16f,
                                    onClick = onSpeakTts
                                )
                            }
                            if (showReroll) {
                                PreviewActionIcon(
                                    icon = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.widget_cd_reroll),
                                    tint = iconTint,
                                    sizeDp = 16f,
                                    onClick = onReroll
                                )
                            }
                            if (showKnown) {
                                PreviewActionIcon(
                                    icon = Icons.Rounded.Check,
                                    contentDescription = stringResource(R.string.widget_cd_known),
                                    tint = iconTint,
                                    sizeDp = 16f,
                                    onClick = onMarkKnown
                                )
                            }
                        }
                    }
                }
            }

            WidgetBreakpoint.WIDE_STRIP -> {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (config.showLevelBadge && word.level.isNotBlank()) {
                                LevelBadgePreview(word.level, resolvedColors)
                            }
                            if (hanziBitmap != null) {
                                Image(
                                    bitmap = hanziBitmap,
                                    contentDescription = stringResource(R.string.widget_cd_hanzi),
                                    modifier = Modifier.height(38.dp)
                                )
                            }
                            val secondaryTrad = WidgetInteractionLogic.secondaryTraditionalText(word, config.scriptMode)
                            if (secondaryTrad != null) {
                                Text(
                                    text = secondaryTrad,
                                    color = Color(resolvedColors.meaningColorArgb),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (showPinyin) {
                                PinyinPreviewText(
                                    pinyin = word.pinyin,
                                    config = config,
                                    resolvedColors = resolvedColors,
                                    fontSizeSp = pinyinSp,
                                    maxLines = 1,
                                    textAlign = TextAlign.Start
                                )
                            }
                            if (showMeaning) {
                                Text(
                                    text = word.primaryMeaning,
                                    color = Color(resolvedColors.meaningColorArgb),
                                    fontSize = meaningSp.sp,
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
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (showSpeak) {
                                PreviewActionIcon(
                                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.widget_cd_speak),
                                    tint = iconTint,
                                    sizeDp = 18f,
                                    onClick = onSpeakTts
                                )
                            }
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
                                modifier = Modifier.heightIn(max = if (isHiddenStageZero) 50.dp else 38.dp)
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
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = word.primaryMeaning,
                                color = Color(resolvedColors.meaningColorArgb),
                                fontSize = meaningSp.sp,
                                lineHeight = (meaningSp + 2f).sp,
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
                                    modifier = Modifier.heightIn(max = if (isHiddenStageZero) 68.dp else 54.dp)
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
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = word.primaryMeaning,
                                    color = Color(resolvedColors.meaningColorArgb),
                                    fontSize = meaningSp.sp,
                                    lineHeight = (meaningSp + 2f).sp,
                                    maxLines = if (heightDp >= 200f) 3 else 2,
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
    selected: GridPreset,
    forceDarkMode: Boolean,
    onSelect: (GridPreset) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { preset ->
            val isSelected = preset == selected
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
                    .clickable { onSelect(preset) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preset.label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun LevelBadgePreview(
    level: String,
    resolvedColors: ResolvedWidgetColors,
    modifier: Modifier = Modifier
) {
    Text(
        text = level,
        color = Color(WidgetSurfaceRenderer.applyAlpha(resolvedColors.accentColorArgb, 0.85f)),
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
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
    textAlign: TextAlign = TextAlign.Center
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
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Medium,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign
        )
    } else {
        Text(
            text = pinyin,
            color = Color(resolvedColors.pinyinColorArgb),
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Medium,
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
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size((sizeDp + 6f).dp)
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
