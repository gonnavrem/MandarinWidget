package io.github.gonnavrem.mandarinwidget.widget.render

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.util.Log
import io.github.gonnavrem.mandarinwidget.domain.model.BackgroundStyle
import io.github.gonnavrem.mandarinwidget.domain.model.ColorSchemeMode
import io.github.gonnavrem.mandarinwidget.domain.model.HanziFont
import io.github.gonnavrem.mandarinwidget.domain.model.ToneColorTarget
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetConfig
import io.github.gonnavrem.mandarinwidget.domain.pinyin.PinyinUtils
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class ResolvedWidgetColors(
    val backgroundStartArgb: Int,
    val backgroundEndArgb: Int,
    val hanziColorArgb: Int,
    val pinyinColorArgb: Int,
    val meaningColorArgb: Int,
    val accentColorArgb: Int,
    val badgeBackgroundArgb: Int,
    val badgeTextArgb: Int,
    val borderColorArgb: Int
)

/**
 * Loads and caches bundled SIL OFL 1.1 CJK fonts via API 29+ [Typeface.CustomFallbackBuilder]
 * with a system CJK fallback so rare characters in custom lists never render as missing glyphs.
 */
object HanziFontProvider {

    private const val TAG = "HanziFontProvider"
    private val cache = ConcurrentHashMap<HanziFont, Typeface>()

    fun getTypeface(context: Context, font: HanziFont): Typeface {
        val assetFile = font.assetFileName ?: return Typeface.SANS_SERIF
        return cache.computeIfAbsent(font) {
            loadWithSystemFallback(context.applicationContext, assetFile)
        }
    }

    private fun loadWithSystemFallback(context: Context, assetFile: String): Typeface {
        return try {
            val customFont = Font.Builder(context.assets, "fonts/$assetFile").build()
            val customFamily = FontFamily.Builder(customFont).build()
            Typeface.CustomFallbackBuilder(customFamily)
                .setSystemFallback("sans-serif")
                .build()
        } catch (e: IOException) {
            Log.e(TAG, "Failed to load bundled font fonts/$assetFile; falling back to sans-serif", e)
            Typeface.SANS_SERIF
        }
    }
}

/**
 * Shared surface renderer used identically by [io.github.gonnavrem.mandarinwidget.widget.MandarinWidgetProvider]
 * and the Compose Widget Studio preview canvas.
 */
object WidgetSurfaceRenderer {

    fun resolveColors(
        context: Context,
        config: WidgetConfig,
        forceDarkMode: Boolean? = null
    ): ResolvedWidgetColors {
        val isDark = forceDarkMode ?: isSystemNightMode(context)
        val useMaterialYou = config.colorSchemeMode == ColorSchemeMode.MATERIAL_YOU
        val useMaterialBg = useMaterialYou || config.backgroundStyle == BackgroundStyle.MATERIAL_YOU_SURFACE

        val bgStart = if (useMaterialBg) {
            context.getColor(
                if (isDark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10
            )
        } else {
            config.backgroundColorArgb
        }

        val bgEnd = if (useMaterialBg) {
            context.getColor(
                if (isDark) android.R.color.system_neutral1_800 else android.R.color.system_neutral1_50
            )
        } else {
            config.backgroundGradientEndArgb
        }

        val hanziColor = if (useMaterialYou) {
            context.getColor(
                if (isDark) android.R.color.system_neutral1_50 else android.R.color.system_neutral1_900
            )
        } else {
            config.hanziColorArgb
        }

        val accentColor = if (useMaterialYou) {
            context.getColor(
                if (isDark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
            )
        } else {
            config.accentColorArgb
        }

        val pinyinColor = if (useMaterialYou) {
            accentColor
        } else {
            config.pinyinColorArgb
        }

        val meaningColor = if (useMaterialYou) {
            context.getColor(
                if (isDark) android.R.color.system_neutral2_200 else android.R.color.system_neutral2_700
            )
        } else {
            config.meaningColorArgb
        }

        val badgeBackground = applyAlpha(accentColor, 0.18f)
        val badgeText = accentColor
        val borderColor = if (useMaterialYou) {
            context.getColor(
                if (isDark) android.R.color.system_neutral2_600 else android.R.color.system_neutral2_300
            )
        } else {
            config.borderColorArgb
        }

        return ResolvedWidgetColors(
            backgroundStartArgb = bgStart,
            backgroundEndArgb = bgEnd,
            hanziColorArgb = hanziColor,
            pinyinColorArgb = pinyinColor,
            meaningColorArgb = meaningColor,
            accentColorArgb = accentColor,
            badgeBackgroundArgb = badgeBackground,
            badgeTextArgb = badgeText,
            borderColorArgb = borderColor
        )
    }

    fun renderBackgroundBitmap(
        context: Context,
        config: WidgetConfig,
        widthPx: Int,
        heightPx: Int,
        forceDarkMode: Boolean? = null
    ): Bitmap {
        val safeW = max(1, widthPx)
        val safeH = max(1, heightPx)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val colors = resolveColors(context, config, forceDarkMode)
        val density = context.resources.displayMetrics.density
        val cornerRadiusPx = resolveCornerRadiusPx(context, config, density)
            .coerceAtMost(min(safeW, safeH) / 2f)

        val opacity = config.backgroundOpacity.coerceIn(0f, 1f)
        val rect = RectF(0f, 0f, safeW.toFloat(), safeH.toFloat())

        if (opacity > 0f) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                when (config.backgroundStyle) {
                    BackgroundStyle.GRADIENT -> {
                        val startColor = applyAlpha(colors.backgroundStartArgb, opacity)
                        val endColor = applyAlpha(colors.backgroundEndArgb, opacity)
                        shader = buildAngledGradient(
                            width = safeW.toFloat(),
                            height = safeH.toFloat(),
                            angleDegrees = config.gradientAngleDegrees,
                            startColor = startColor,
                            endColor = endColor
                        )
                    }
                    BackgroundStyle.SOLID,
                    BackgroundStyle.MATERIAL_YOU_SURFACE -> {
                        color = applyAlpha(colors.backgroundStartArgb, opacity)
                    }
                }
            }
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, fillPaint)
        }

        val borderOpacity = config.borderOpacity.coerceIn(0f, 1f)
        if (config.showBorder && borderOpacity > 0f && config.borderWidthDp > 0f) {
            val strokePx = (config.borderWidthDp * density).coerceAtLeast(1f)
            val halfStroke = strokePx / 2f
            val borderRect = RectF(
                halfStroke,
                halfStroke,
                safeW.toFloat() - halfStroke,
                safeH.toFloat() - halfStroke
            )
            val borderRadius = (cornerRadiusPx - halfStroke).coerceAtLeast(0f)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = applyAlpha(colors.borderColorArgb, borderOpacity)
            }
            canvas.drawRoundRect(borderRect, borderRadius, borderRadius, strokePaint)
        }

        return bitmap
    }

    private fun resolveCornerRadiusPx(context: Context, config: WidgetConfig, density: Float): Float {
        if (config.useAdaptiveCornerRadius) {
            return context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
        }
        return (config.cornerRadiusDp.coerceAtLeast(0f)) * density
    }

    private fun buildAngledGradient(
        width: Float,
        height: Float,
        angleDegrees: Float,
        startColor: Int,
        endColor: Int
    ): LinearGradient {
        val radians = Math.toRadians(angleDegrees.toDouble())
        val dx = cos(radians).toFloat()
        val dy = sin(radians).toFloat()
        val halfW = width / 2f
        val halfH = height / 2f
        val radius = kotlin.math.hypot(halfW.toDouble(), halfH.toDouble()).toFloat()
        val x0 = halfW - dx * radius
        val y0 = halfH - dy * radius
        val x1 = halfW + dx * radius
        val y1 = halfH + dy * radius
        return LinearGradient(x0, y0, x1, y1, startColor, endColor, Shader.TileMode.CLAMP)
    }

    private fun isSystemNightMode(context: Context): Boolean {
        val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    fun applyAlpha(argb: Int, alphaFraction: Float): Int {
        val alpha = (alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(argb), Color.green(argb), Color.blue(argb))
    }
}

/**
 * Renders density-aware Hanzi onto an ARGB_8888 [Bitmap] using bundled CJK fonts with
 * automatic fit scaling for multi-character words and optional per-character tone coloring.
 */
object HanziBitmapRenderer {

    fun renderHanziBitmap(
        context: Context,
        hanzi: String,
        pinyin: String,
        config: WidgetConfig,
        resolvedColors: ResolvedWidgetColors,
        maxWidthPx: Int,
        maxHeightPx: Int,
        scaleMultiplier: Float = 1.0f
    ): Bitmap {
        val safeMaxW = max(1, maxWidthPx)
        val safeMaxH = max(1, maxHeightPx)
        val text = hanzi.trim()
        if (text.isEmpty()) {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }

        val density = context.resources.displayMetrics.density
        val typeface = HanziFontProvider.getTypeface(context, config.hanziFont)
        val desiredPx = (config.hanziSizeSp.coerceIn(14f, 72f) * density * scaleMultiplier)
            .coerceAtLeast(10f * density)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            this.typeface = typeface
            textSize = desiredPx
            color = resolvedColors.hanziColorArgb
        }

        val padX = (4f * density).roundToInt()
        val padY = (2f * density).roundToInt()
        val availableW = max(1f, (safeMaxW - padX * 2).toFloat())
        val availableH = max(1f, (safeMaxH - padY * 2).toFloat())

        // Auto-fit text size cleanly for 1–4+ characters within available bounds.
        var measuredWidth = paint.measureText(text)
        var fm = paint.fontMetrics
        var measuredHeight = fm.descent - fm.ascent

        val widthScale = if (measuredWidth > availableW && measuredWidth > 0f) {
            availableW / measuredWidth
        } else {
            1f
        }
        val heightScale = if (measuredHeight > availableH && measuredHeight > 0f) {
            availableH / measuredHeight
        } else {
            1f
        }
        val fitScale = min(widthScale, heightScale)
        if (fitScale < 1f) {
            paint.textSize = (paint.textSize * fitScale).coerceAtLeast(8f * density)
            measuredWidth = paint.measureText(text)
            fm = paint.fontMetrics
            measuredHeight = fm.descent - fm.ascent
        }

        val bmpW = (measuredWidth + padX * 2).roundToInt().coerceIn(1, safeMaxW)
        val bmpH = (measuredHeight + padY * 2).roundToInt().coerceIn(1, safeMaxH)
        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val startX = ((bmpW - measuredWidth) / 2f).coerceAtLeast(0f)
        val baselineY = ((bmpH - measuredHeight) / 2f) - fm.ascent

        val colorizeHanzi = config.toneColorTarget == ToneColorTarget.HANZI_ONLY ||
            config.toneColorTarget == ToneColorTarget.BOTH

        if (!colorizeHanzi) {
            paint.color = resolvedColors.hanziColorArgb
            canvas.drawText(text, startX, baselineY, paint)
            return bitmap
        }

        val tones = PinyinUtils.extractTones(pinyin)
        if (tones.isEmpty()) {
            paint.color = resolvedColors.hanziColorArgb
            canvas.drawText(text, startX, baselineY, paint)
            return bitmap
        }

        var toneIndex = 0
        var offset = 0
        while (offset < text.length) {
            val codePoint = text.codePointAt(offset)
            val charCount = Character.charCount(codePoint)
            val glyph = text.substring(offset, offset + charCount)
            val xPos = startX + paint.measureText(text, 0, offset)

            val isCjkOrLetter = Character.isIdeographic(codePoint) || Character.isLetter(codePoint)
            paint.color = if (isCjkOrLetter && toneIndex < tones.size) {
                PinyinUtils.toneColor(tones[toneIndex++], config.tonePalette)
            } else {
                resolvedColors.hanziColorArgb
            }
            canvas.drawText(glyph, xPos, baselineY, paint)
            offset += charCount
        }

        return bitmap
    }
}
