package com.example.model

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

sealed interface PictureCommand {
    data class DrawSound(val sound: SoundObject, val title: String = sound.name) : PictureCommand
    data class DrawPitch(val pitch: PitchObject, val fMin: Double = 50.0, val fMax: Double = 500.0, val speckle: Boolean = false) : PictureCommand
    data class DrawFormants(val formant: FormantObject, val maxFreq: Double = 5500.0) : PictureCommand
    data class DrawIntensity(val intensity: IntensityObject, val minDb: Double = 30.0, val maxDb: Double = 100.0) : PictureCommand
    data class DrawSpectrum(val spectrum: SpectrumObject, val maxFreq: Double = 5000.0) : PictureCommand
    data class DrawTextGrid(val textGrid: TextGridObject) : PictureCommand
    data class TextTop(val text: String, val far: Boolean = true) : PictureCommand
    data object DrawInnerBox : PictureCommand
    data class MarksLeft(val step: Double, val label: String = "") : PictureCommand
    data class MarksBottom(val step: Double, val label: String = "") : PictureCommand
}

object PictureRenderer {

    fun renderToBitmap(commands: List<PictureCommand>, widthPx: Int = 1600, heightPx: Int = 1000): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawIntoAndroidCanvas(canvas, commands, widthPx.toFloat(), heightPx.toFloat())
        return bmp
    }

    fun writePdf(commands: List<PictureCommand>, output: OutputStream, widthPt: Int = 842, heightPt: Int = 595) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(widthPt, heightPt, 1).create()
        val page = doc.startPage(pageInfo)
        drawIntoAndroidCanvas(page.canvas, commands, widthPt.toFloat(), heightPt.toFloat())
        doc.finishPage(page)
        doc.writeTo(output)
        doc.close()
    }

    private fun drawIntoAndroidCanvas(
        canvas: Canvas,
        commands: List<PictureCommand>,
        width: Float,
        height: Float
    ) {
        canvas.drawColor(android.graphics.Color.WHITE)
        val marginL = width * 0.11f
        val marginR = width * 0.07f
        val marginT = height * 0.12f
        val marginB = height * 0.14f
        val plotW = (width - marginL - marginR).coerceAtLeast(100f)
        val plotH = (height - marginT - marginB).coerceAtLeast(100f)

        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0F172A")
            strokeWidth = max(1.5f, width / 600f)
            style = Paint.Style.STROKE
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = max(12f, width / 58f)
            typeface = Typeface.SANS_SERIF
        }

        // Determine shared time bounds across time-domain objects
        var tMin = Double.POSITIVE_INFINITY
        var tMax = Double.NEGATIVE_INFINITY
        for (cmd in commands) {
            val bounds = when (cmd) {
                is PictureCommand.DrawSound -> cmd.sound.xmin to cmd.sound.xmax
                is PictureCommand.DrawPitch -> cmd.pitch.xmin to cmd.pitch.xmax
                is PictureCommand.DrawFormants -> cmd.formant.xmin to cmd.formant.xmax
                is PictureCommand.DrawIntensity -> cmd.intensity.xmin to cmd.intensity.xmax
                is PictureCommand.DrawTextGrid -> cmd.textGrid.xmin to cmd.textGrid.xmax
                else -> null
            }
            if (bounds != null) {
                tMin = min(tMin, bounds.first)
                tMax = max(tMax, bounds.second)
            }
        }
        if (!tMin.isFinite() || !tMax.isFinite() || tMax <= tMin) {
            tMin = 0.0
            tMax = 1.0
        }

        for (cmd in commands) {
            when (cmd) {
                is PictureCommand.DrawSound -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.parseColor("#1E3A8A")
                        strokeWidth = max(1.2f, width / 800f)
                        style = Paint.Style.STROKE
                    }
                    val samples = cmd.sound.monoSamples()
                    if (samples.isNotEmpty()) {
                        val path = Path()
                        val bins = min(samples.size, plotW.toInt().coerceAtLeast(200))
                        val midY = marginT + plotH / 2f
                        val scaleY = plotH * 0.45f
                        for (b in 0 until bins) {
                            val idx = (b.toLong() * (samples.size - 1) / max(1, bins - 1)).toInt()
                            val x = marginL + b.toFloat() / max(1, bins - 1) * plotW
                            val y = midY - samples[idx] * scaleY
                            if (b == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        canvas.drawPath(path, p)
                    }
                }
                is PictureCommand.DrawPitch -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.parseColor("#0284C7")
                        strokeWidth = max(2f, width / 420f)
                        style = if (cmd.speckle) Paint.Style.FILL else Paint.Style.STROKE
                    }
                    val spanT = (tMax - tMin).coerceAtLeast(1e-6)
                    val spanF = (cmd.fMax - cmd.fMin).coerceAtLeast(1.0)
                    var prevX: Float? = null
                    var prevY: Float? = null
                    for (fr in cmd.pitch.frames) {
                        if (!fr.isVoiced) {
                            prevX = null; prevY = null; continue
                        }
                        val x = marginL + ((fr.time - tMin) / spanT).toFloat() * plotW
                        val y = marginT + plotH - (((fr.frequencyHz - cmd.fMin) / spanF).toFloat().coerceIn(0f, 1f)) * plotH
                        if (cmd.speckle) {
                            canvas.drawCircle(x, y, max(2.5f, width / 400f), p)
                        } else {
                            if (prevX != null && prevY != null) canvas.drawLine(prevX, prevY, x, y, p)
                            prevX = x; prevY = y
                        }
                    }
                }
                is PictureCommand.DrawFormants -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.parseColor("#DC2626")
                        style = Paint.Style.FILL
                    }
                    val spanT = (tMax - tMin).coerceAtLeast(1e-6)
                    val r = max(2f, width / 450f)
                    for (fr in cmd.formant.frames) {
                        val x = marginL + ((fr.time - tMin) / spanT).toFloat() * plotW
                        for (fm in fr.formants) {
                            val y = marginT + plotH - ((fm.frequencyHz / cmd.maxFreq).toFloat().coerceIn(0f, 1f)) * plotH
                            canvas.drawCircle(x, y, r, p)
                        }
                    }
                }
                is PictureCommand.DrawIntensity -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.parseColor("#D97706")
                        strokeWidth = max(2f, width / 420f)
                        style = Paint.Style.STROKE
                    }
                    val spanT = (tMax - tMin).coerceAtLeast(1e-6)
                    val spanDb = (cmd.maxDb - cmd.minDb).coerceAtLeast(1.0)
                    val path = Path()
                    var started = false
                    for (i in cmd.intensity.valuesDb.indices) {
                        val t = cmd.intensity.x1 + i * cmd.intensity.dx
                        val db = cmd.intensity.valuesDb[i]
                        if (!db.isFinite()) continue
                        val x = marginL + ((t - tMin) / spanT).toFloat() * plotW
                        val y = marginT + plotH - (((db - cmd.minDb) / spanDb).toFloat().coerceIn(0f, 1f)) * plotH
                        if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                    }
                    canvas.drawPath(path, p)
                }
                is PictureCommand.DrawSpectrum -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.parseColor("#0F4C81")
                        strokeWidth = max(1.8f, width / 550f)
                        style = Paint.Style.STROKE
                    }
                    val path = Path()
                    val maxF = cmd.maxFreq.coerceAtLeast(100.0)
                    var started = false
                    for (i in 0 until cmd.spectrum.numBins) {
                        val f = i * cmd.spectrum.df
                        if (f > maxF) break
                        val db = cmd.spectrum.binDb(i).coerceIn(-100.0, 20.0)
                        val x = marginL + (f / maxF).toFloat() * plotW
                        val y = marginT + plotH - (((db + 100.0) / 120.0).toFloat()) * plotH
                        if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                    }
                    canvas.drawPath(path, p)
                }
                is PictureCommand.DrawTextGrid -> {
                    val tgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.parseColor("#4F46E5")
                        strokeWidth = max(1.5f, width / 700f)
                    }
                    val tierCount = cmd.textGrid.tiers.size.coerceAtLeast(1)
                    val tierBandH = (plotH * 0.28f) / tierCount
                    val baseTop = marginT + plotH * 0.72f
                    val spanT = (tMax - tMin).coerceAtLeast(1e-6)
                    cmd.textGrid.tiers.forEachIndexed { idx, tier ->
                        val top = baseTop + idx * tierBandH
                        canvas.drawLine(marginL, top, marginL + plotW, top, tgPaint)
                        if (tier is IntervalTier) {
                            for (iv in tier.intervals) {
                                val x0 = marginL + ((iv.xmin - tMin) / spanT).toFloat() * plotW
                                val x1 = marginL + ((iv.xmax - tMin) / spanT).toFloat() * plotW
                                canvas.drawLine(x1, top, x1, top + tierBandH, tgPaint)
                                if (iv.text.isNotBlank()) {
                                    textPaint.textAlign = Paint.Align.CENTER
                                    canvas.drawText(iv.text, (x0 + x1) / 2f, top + tierBandH * 0.65f, textPaint)
                                }
                            }
                        }
                    }
                }
                is PictureCommand.DrawInnerBox -> {
                    canvas.drawRect(marginL, marginT, marginL + plotW, marginT + plotH, axisPaint)
                }
                is PictureCommand.TextTop -> {
                    textPaint.textAlign = Paint.Align.CENTER
                    textPaint.isFakeBoldText = true
                    canvas.drawText(cmd.text, marginL + plotW / 2f, marginT * 0.6f, textPaint)
                    textPaint.isFakeBoldText = false
                }
                is PictureCommand.MarksLeft -> {
                    textPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(cmd.label, marginL - 12f, marginT + plotH / 2f, textPaint)
                }
                is PictureCommand.MarksBottom -> {
                    textPaint.textAlign = Paint.Align.CENTER
                    val label = cmd.label.ifBlank { "Time (s)" }
                    canvas.drawText(label, marginL + plotW / 2f, marginT + plotH + marginB * 0.6f, textPaint)
                }
            }
        }
    }
}
