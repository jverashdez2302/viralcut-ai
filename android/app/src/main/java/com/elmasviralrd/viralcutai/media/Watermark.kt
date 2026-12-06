package com.elmasviralrd.viralcutai.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

/**
 * Marca de agua opcional "@ElMásViralRD" para la exportación local.
 *
 * Se dibuja sobre un bitmap transparente del tamaño exacto del video de
 * salida (p. ej. 1080x1920) y se aplica con Media3 OverlayEffect
 * (BitmapOverlay): como el bitmap cubre todo el cuadro, la marca queda
 * centrada sin necesidad de ajustes de posición. Texto blanco al 50% de
 * opacidad con borde negro, igual que la marca que usa El Más Viral RD
 * en sus clips. Es OPCIONAL y nunca obligatoria: sin activar el interruptor
 * en el editor no se añade nada.
 *
 * Límite honesto: la marca solo se aplica en la exportación LOCAL. El
 * render del servidor (server.js) no acepta logo ni marca: su filtro es
 * fijo (escala + recorte 1080x1920 + subtítulos) y no hay parámetro para
 * superponer una imagen.
 */
object Watermark {

    const val TEXT = "@ElMásViralRD"

    /** Opacidad del 50% (128/255), como la marca de El Más Viral RD. */
    private const val ALPHA_50_PERCENT = 128

    fun createBitmap(width: Int, height: Int, text: String = TEXT): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val textSize = width * 0.055f
        val outlinePaint = Paint().apply {
            color = Color.BLACK
            alpha = ALPHA_50_PERCENT
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeWidth = textSize * 0.09f
            isAntiAlias = true
        }
        val fillPaint = Paint().apply {
            color = Color.WHITE
            alpha = ALPHA_50_PERCENT
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val x = width / 2f
        val y = height / 2f - (fillPaint.descent() + fillPaint.ascent()) / 2f
        canvas.drawText(text, x, y, outlinePaint)
        canvas.drawText(text, x, y, fillPaint)
        return bitmap
    }
}
