package dev.sevenmod.higurashi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.sevenmod.higurashi.data.AppSettings
import dev.sevenmod.higurashi.engine.VnState
import kotlin.math.roundToInt

// Hardware bilinear on Mali-G57: good enough for upscaled VN art, far cheaper
// than the High path, and it keeps the GPU from thermal-throttling off 60 FPS.
private val STAGE_FILTER = FilterQuality.Medium

/**
 * Draws background, sprites, flash and shake into one canvas at a fixed
 * 16:9 stage, letterboxed or cropped according to the scale mode.
 */
@Composable
fun StageCanvas(state: VnState, settings: AppSettings, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stage = stageRect(size.width, size.height, settings.scaleMode)
        val ox = stage[0] + state.shakeX
        val oy = stage[1] + state.shakeY
        val sw = stage[2]
        val sh = stage[3]

        drawRect(Color.Black)

        // Only touch the previous background while a crossfade is actually in
        // flight. Once prevBgAlpha hits zero the runtime nulls it out, so the
        // GPU draws one background per frame at rest, not two.
        val prev = state.prevBgImage
        if (prev != null && state.prevBgAlpha > 0.01f) {
            drawCover(prev, ox, oy, sw, sh, state.prevBgAlpha)
        }
        state.bgImage?.let { img ->
            val a = if (prev != null && state.prevBgAlpha > 0.01f) 1f - state.prevBgAlpha else 1f
            drawCover(img, ox, oy, sw, sh, a.coerceIn(0f, 1f))
        }

        val layers = state.sprites.keys.sorted()
        for (layer in layers) {
            val sp = state.sprites[layer] ?: continue
            val img = sp.image ?: continue
            if (sp.alpha <= 0.01f) continue
            drawSprite(img, ox, oy, sw, sh, sp.xFraction, sp.yFraction, sp.scale, sp.alpha)
        }

        if (state.screenFlashAlpha > 0.01f) {
            drawRect(Color.White.copy(alpha = state.screenFlashAlpha.coerceIn(0f, 1f)))
        }
    }
}

/** Returns x, y, width, height of the 16:9 stage inside the view. */
private fun stageRect(w: Float, h: Float, mode: String): FloatArray {
    val target = 16f / 9f
    val current = if (h <= 0f) target else w / h
    return when (mode) {
        "stretch" -> floatArrayOf(0f, 0f, w, h)
        "crop" -> if (current > target) {
            val sh = w / target
            floatArrayOf(0f, (h - sh) / 2f, w, sh)
        } else {
            val sw = h * target
            floatArrayOf((w - sw) / 2f, 0f, sw, h)
        }
        else -> if (current > target) {
            val sw = h * target
            floatArrayOf((w - sw) / 2f, 0f, sw, h)
        } else {
            val sh = w / target
            floatArrayOf(0f, (h - sh) / 2f, w, sh)
        }
    }
}

/** Background: fill the stage, centre-cropping whatever overflows. */
private fun DrawScope.drawCover(
    img: ImageBitmap,
    x: Float, y: Float, w: Float, h: Float,
    alpha: Float
) {
    val iw = img.width.toFloat()
    val ih = img.height.toFloat()
    if (iw <= 0f || ih <= 0f) return
    val scale = maxOf(w / iw, h / ih)
    val srcW = (w / scale).coerceAtMost(iw)
    val srcH = (h / scale).coerceAtMost(ih)
    val srcX = ((iw - srcW) / 2f).coerceAtLeast(0f)
    val srcY = ((ih - srcH) / 2f).coerceAtLeast(0f)
    drawImage(
        image = img,
        srcOffset = IntOffset(srcX.roundToInt(), srcY.roundToInt()),
        srcSize = IntSize(srcW.roundToInt().coerceAtLeast(1), srcH.roundToInt().coerceAtLeast(1)),
        dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
        dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        alpha = alpha,
        filterQuality = STAGE_FILTER
    )
}

/**
 * Sprite: height-matched to the stage, anchored at the bottom, centred on
 * xFraction. Mod sprites are full-height character sheets, so this lines up
 * with how the PC build composites them.
 */
private fun DrawScope.drawSprite(
    img: ImageBitmap,
    x: Float, y: Float, w: Float, h: Float,
    xFraction: Float, yFraction: Float,
    zoom: Float, alpha: Float
) {
    val iw = img.width.toFloat()
    val ih = img.height.toFloat()
    if (iw <= 0f || ih <= 0f) return
    val scale = (h / ih) * zoom
    val dw = iw * scale
    val dh = ih * scale
    val left = x + w * xFraction - dw / 2f
    val top = y + h - dh + h * yFraction
    drawImage(
        image = img,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(img.width, img.height),
        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
        dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
        alpha = alpha.coerceIn(0f, 1f),
        filterQuality = STAGE_FILTER
    )
}
