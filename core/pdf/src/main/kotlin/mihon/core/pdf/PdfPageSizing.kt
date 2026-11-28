package mihon.core.pdf

import kotlin.math.floor

/**
 * Pure, JVM-testable sizing and validation rules used by [PdfDocument].
 *
 * This object deliberately has no dependency on the Android framework so that
 * the bounds and scaling rules can be unit tested without an Android SDK.
 */
object PdfPageSizing {
    /** A decoded page size in pixels. */
    data class PageSize(val width: Int, val height: Int)

    /**
     * Validates a 0-based page index against [pageCount].
     *
     * @throws IllegalArgumentException if [pageCount] is negative or [index] is outside `0 until pageCount`.
     */
    fun requireValidIndex(index: Int, pageCount: Int) {
        require(pageCount >= 0) { "pageCount must be non-negative but was $pageCount" }
        require(index >= 0) { "page index must be 0-based and non-negative but was $index" }
        require(index < pageCount) { "page index $index is out of bounds for $pageCount page(s)" }
    }

    /**
     * Validates the caller-supplied bitmap size caps.
     *
     * @throws IllegalArgumentException if either cap is not positive.
     */
    fun requireValidTargets(maxWidth: Int, maxHeight: Int) {
        require(maxWidth > 0) { "targetMaxWidth must be positive but was $maxWidth" }
        require(maxHeight > 0) { "targetMaxHeight must be positive but was $maxHeight" }
    }

    /**
     * Returns the largest uniform scale at which a `pageWidth` x `pageHeight`
     * page still fits inside both caps. Upscaling is allowed; only the caps
     * constrain the result.
     *
     * @throws IllegalArgumentException if page dimensions or caps are not positive.
     */
    fun scaleFor(pageWidth: Int, pageHeight: Int, maxWidth: Int, maxHeight: Int): Float {
        require(pageWidth > 0) { "page width must be positive but was $pageWidth" }
        require(pageHeight > 0) { "page height must be positive but was $pageHeight" }
        requireValidTargets(maxWidth, maxHeight)
        return minOf(maxWidth.toFloat() / pageWidth, maxHeight.toFloat() / pageHeight)
    }

    /**
     * Computes the decoded bitmap size for a page, guaranteeing that neither
     * dimension exceeds its cap even with floating point rounding.
     */
    fun fitWithin(pageWidth: Int, pageHeight: Int, maxWidth: Int, maxHeight: Int): PageSize {
        val scale = scaleFor(pageWidth, pageHeight, maxWidth, maxHeight).toDouble()
        return PageSize(
            width = scaledDimension(pageWidth, scale, maxWidth),
            height = scaledDimension(pageHeight, scale, maxHeight),
        )
    }

    private fun scaledDimension(dimension: Int, scale: Double, cap: Int): Int {
        val value = floor(dimension.toDouble() * scale)
        // Coerce in Long space to avoid Int overflow before clamping, and
        // keep the size at least 1px because Bitmap.createBitmap requires it.
        return value.toLong().coerceIn(1L, cap.toLong()).toInt()
    }
}
