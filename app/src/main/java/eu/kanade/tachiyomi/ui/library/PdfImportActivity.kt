package eu.kanade.tachiyomi.ui.library

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.tachiyomi.util.view.setComposeContent
import mihon.core.migration.Migrator
import mihon.core.pdf.PdfFormats

/**
 * Entry point for PDF files opened/shared from other apps.
 *
 * The main activity's document-intent detection is EPUB-only, so PDFs get
 * their own exported activity that hands the URIs to the existing import
 * screen (which routes PDFs into the page-based local source).
 */
class PdfImportActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uris = incomingPdfUris(intent)
        if (uris.isEmpty()) {
            finish()
            return
        }

        uris.forEach { uri ->
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        Migrator.awaitAndRelease()

        setComposeContent {
            Navigator(
                screen = ImportEpubScreen(
                    initialUriStrings = uris.map(Uri::toString),
                    closeActivityOnDone = true,
                ),
            )
        }
    }

    private fun incomingPdfUris(intent: Intent): List<Uri> {
        val candidates = when (intent.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.toList().orEmpty()
            }
            else -> emptyList()
        }

        return candidates.filter { uri ->
            val name = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) cursor.getString(nameIndex) else null
            } ?: uri.lastPathSegment
            name?.let(PdfFormats::isPdf) == true
        }
    }
}
