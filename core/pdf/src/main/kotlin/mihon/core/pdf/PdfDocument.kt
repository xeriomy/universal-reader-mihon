package mihon.core.pdf

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File

/**
 * A single PDF document opened once and rendered to page images on demand.
 *
 * The underlying [PdfRenderer] is not thread safe, so all page access is
 * serialized behind [lock]. The document produces bitmap images only: there
 * is no text extraction, reflow or search.
 *
 * @param file the PDF file to open for reading.
 */
class PdfDocument(file: File) : Closeable {
    private val fileDescriptor: ParcelFileDescriptor
    private val renderer: PdfRenderer
    private val lock = Any()

    @Volatile
    private var closed = false

    val pageCount: Int

    init {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val created = try {
            PdfRenderer(descriptor)
        } catch (t: Throwable) {
            descriptor.close()
            throw t
        }
        fileDescriptor = descriptor
        renderer = created
        pageCount = try {
            created.pageCount
        } catch (t: Throwable) {
            created.close()
            descriptor.close()
            throw t
        }
    }

    /**
     * Renders one page into a bitmap no larger than [targetMaxWidth] x [targetMaxHeight].
     *
     * @param index 0-based page index.
     * @throws IllegalArgumentException if [index] is out of bounds or the caps are not positive.
     * @throws IllegalStateException if this document has been closed.
     */
    fun renderPage(index: Int, targetMaxWidth: Int, targetMaxHeight: Int): Bitmap {
        PdfPageSizing.requireValidIndex(index, pageCount)
        PdfPageSizing.requireValidTargets(targetMaxWidth, targetMaxHeight)

        return synchronized(lock) {
            check(!closed) { "PdfDocument is closed" }
            renderer.openPage(index).use { page ->
                val size = PdfPageSizing.fitWithin(page.width, page.height, targetMaxWidth, targetMaxHeight)
                val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
                var rendered = false
                try {
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    rendered = true
                    bitmap
                } finally {
                    if (!rendered) {
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    /** Closes the renderer and its file descriptor. Safe to call more than once. */
    override fun close() {
        synchronized(lock) {
            if (closed) {
                return
            }
            closed = true
            try {
                renderer.close()
            } finally {
                fileDescriptor.close()
            }
        }
    }
}
