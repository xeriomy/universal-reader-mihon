package mihon.core.pdf

/** Pure format detection helpers for PDF files. */
object PdfFormats {
    /**
     * Returns true when [fileName] ends in a `.pdf` extension, ignoring case.
     * A leading path is ignored, so `"/downloads/Book.PDF"` is also detected.
     */
    fun isPdf(fileName: String): Boolean =
        fileName.substringAfterLast('.', missingDelimiterValue = "").equals("pdf", ignoreCase = true)
}
