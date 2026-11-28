package tachiyomi.source.local.io

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.hippo.unifile.UniFile
import mihon.core.pdf.PdfDocument
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

private const val COVER_MAX_SIZE = 640

/**
 * Opens a local PDF backed by [UniFile] with [PdfDocument].
 *
 * [PdfDocument] needs a seekable [File]. Most local-source files expose a real
 * path, but SAF-backed directories only have a content URI, so those are staged
 * in the app cache for the duration of [block] and removed afterwards.
 */
internal fun <T> UniFile.usePdfDocument(
    context: Context,
    block: (PdfDocument) -> T,
): T? {
    val path = filePath
    if (!path.isNullOrBlank()) {
        return PdfDocument(File(path)).use(block)
    }

    val staged = File.createTempFile("local_pdf_", ".pdf", context.cacheDir)
    return try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            staged.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        PdfDocument(staged).use(block)
    } finally {
        staged.delete()
    }
}

/**
 * Renders the first page of [document] as a JPEG cover stream.
 *
 * PDF pages are painted onto an opaque white canvas so the resulting JPEG has
 * no transparent (black) areas. Returns null for an empty document.
 */
internal fun renderPdfCoverStream(document: PdfDocument): InputStream? {
    if (document.pageCount == 0) return null

    val rendered = document.renderPage(0, COVER_MAX_SIZE, COVER_MAX_SIZE)
    val opaque = Bitmap.createBitmap(rendered.width, rendered.height, Bitmap.Config.RGB_565)
    return try {
        Canvas(opaque).run {
            drawColor(Color.WHITE)
            drawBitmap(rendered, 0f, 0f, null)
        }
        val bytes = ByteArrayOutputStream().use { output ->
            opaque.compress(Bitmap.CompressFormat.JPEG, 85, output)
            output.toByteArray()
        }
        ByteArrayInputStream(bytes)
    } finally {
        opaque.recycle()
        rendered.recycle()
    }
}
