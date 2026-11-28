package eu.kanade.tachiyomi.ui.reader.loader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import mihon.core.pdf.PdfDocument
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

private const val MAX_PAGE_WIDTH = 1600
private const val MAX_PAGE_HEIGHT = 2400
private const val JPEG_QUALITY = 88

/**
 * Loader used to load a chapter from a PDF file.
 *
 * PDF pages are rendered to bitmap images on demand; there is deliberately no
 * text selection, reflow or search.
 */
internal class PdfPageLoader(
    private val document: PdfDocument,
    private val onClose: () -> Unit = {},
) : PageLoader() {

    override var isLocal: Boolean = true

    override suspend fun getPages(): List<ReaderPage> {
        return (0 until document.pageCount).map { index ->
            ReaderPage(index).apply {
                stream = {
                    check(!this@PdfPageLoader.isRecycled) { "PdfPageLoader has been recycled" }
                    renderPageAsStream(index)
                }
                status = Page.State.Ready
            }
        }
    }

    override suspend fun loadPage(page: ReaderPage) {
        check(!isRecycled)
    }

    override fun recycle() {
        super.recycle()
        try {
            document.close()
        } finally {
            onClose()
        }
    }

    private fun renderPageAsStream(index: Int): InputStream {
        val rendered = document.renderPage(index, MAX_PAGE_WIDTH, MAX_PAGE_HEIGHT)
        val opaque = Bitmap.createBitmap(rendered.width, rendered.height, Bitmap.Config.RGB_565)
        return try {
            Canvas(opaque).run {
                drawColor(Color.WHITE)
                drawBitmap(rendered, 0f, 0f, null)
            }
            ByteArrayOutputStream().use { output ->
                opaque.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                ByteArrayInputStream(output.toByteArray())
            }
        } finally {
            opaque.recycle()
            rendered.recycle()
        }
    }

    companion object {
        /**
         * Creates a loader for a local-source PDF. Files exposed by SAF have no
         * filesystem path, so they are staged in the cache until the loader is
         * recycled.
         */
        fun from(context: Context, file: UniFile): PdfPageLoader {
            val path = file.filePath
            if (!path.isNullOrBlank()) {
                return PdfPageLoader(PdfDocument(File(path)))
            }

            val staged = File.createTempFile("reader_pdf_", ".pdf", context.cacheDir)
            try {
                context.contentResolver.openInputStream(file.uri)?.use { input ->
                    staged.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Failed to open PDF: ${file.uri}")
                return PdfPageLoader(PdfDocument(staged), onClose = { staged.delete() })
            } catch (t: Throwable) {
                staged.delete()
                throw t
            }
        }
    }
}
