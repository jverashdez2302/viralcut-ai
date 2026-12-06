package com.elmasviralrd.viralcutai.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File

/**
 * Guarda un MP4 en la galería (Movies/ViralCut AI) mediante MediaStore.
 * Extraído de ExportWorker para reutilizarlo también al descargar el clip
 * renderizado en el servidor (modo automático). Sin marcas de agua
 * obligatorias: el archivo se guarda tal cual se exportó o renderizó.
 */
object GallerySaver {

    fun saveMp4ToGallery(context: Context, file: File, title: String): Uri {
        val safeName = title.replace(Regex("[^a-zA-Z0-9-_ ]"), "").trim().take(50).ifBlank { "clip" }
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$safeName.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/ViralCut AI")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("No se pudo crear el archivo en la galería.")
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        } ?: throw IllegalStateException("No se pudo escribir el video exportado.")
        return uri
    }
}
