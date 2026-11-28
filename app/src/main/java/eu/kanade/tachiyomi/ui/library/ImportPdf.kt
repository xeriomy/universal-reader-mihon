package eu.kanade.tachiyomi.ui.library

import android.content.Context
import android.net.Uri
import com.hippo.unifile.UniFile
import eu.kanade.domain.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.source.model.SManga as SourceManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.domain.manga.model.toDomainManga
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.interactor.UpdateManga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.manga.repository.MangaRepository
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.storage.service.StorageManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.UUID

/**
 * Imports PDF documents into the regular local source, so they open in a page
 * viewer. The EPUB import flow registers novels, whose viewer expects text;
 * PDFs are rendered page images instead.
 */
class ImportPdf(
    private val storageManager: StorageManager = Injekt.get(),
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val getMangaByUrlAndSourceId: GetMangaByUrlAndSourceId = Injekt.get(),
    private val mangaRepository: MangaRepository = Injekt.get(),
    private val setMangaCategories: SetMangaCategories = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val syncChaptersWithSource: SyncChaptersWithSource = Injekt.get(),
    private val getLibraryManga: GetLibraryManga = Injekt.get(),
) {
    data class ImportFile(
        val uri: Uri,
        val fileName: String,
        val title: String,
    )

    data class Result(
        val successCount: Int,
        val errors: List<String>,
        val importedUris: List<Uri>,
    )

    suspend fun execute(
        context: Context,
        files: List<ImportFile>,
        customTitle: String?,
        combineAsOne: Boolean,
        autoAddToLibrary: Boolean,
        categoryId: Long?,
        forceUniqueFolderName: Boolean = false,
        onProgress: (current: Int, total: Int, fileName: String) -> Unit,
    ): Result = withContext(Dispatchers.IO) {
        val errors = mutableListOf<String>()
        var successCount = 0
        val importedUrls = mutableListOf<String>()
        val importedUris = mutableListOf<Uri>()

        val localMangaDir = storageManager.getLocalSourceDirectory()
            ?: return@withContext Result(
                successCount = 0,
                errors = listOf("Local source directory not found"),
                importedUris = emptyList(),
            )

        val groups: List<Pair<String, List<ImportFile>>> =
            if (combineAsOne && files.size > 1) {
                listOf((customTitle?.takeIf { it.isNotBlank() } ?: files.first().title) to files)
            } else {
                files.map { file -> file.title to listOf(file) }
            }

        groups.forEachIndexed { groupIndex, (rawTitle, groupFiles) ->
            onProgress(groupIndex + 1, groups.size, groupFiles.first().fileName)

            val title = rawTitle
                .ifBlank { groupFiles.first().fileName.substringBeforeLast('.', groupFiles.first().fileName) }
                .ifBlank { "Imported PDF" }
            val folderName = if (forceUniqueFolderName) {
                uniqueFolderName(title)
            } else {
                sanitizeFileName(title).ifBlank { "Imported PDF" }
            }

            val mangaDir = localMangaDir.createDirectory(folderName)
            if (mangaDir == null) {
                errors += "Failed to create directory for: $title"
                return@forEachIndexed
            }

            var copiedCount = 0
            groupFiles.forEachIndexed { index, file ->
                val fileTitle = file.title.ifBlank { file.fileName.substringBeforeLast('.', file.fileName) }
                val chapterTitle = if (groupFiles.size > 1) {
                    "${(index + 1).toString().padStart(3, '0')} - $fileTitle"
                } else {
                    fileTitle
                }
                val chapterFileName = "${sanitizeFileName(chapterTitle).ifBlank { "Chapter ${index + 1}" }}.pdf"
                if (copyPdf(context, file, mangaDir, chapterFileName, errors)) {
                    copiedCount++
                    importedUris += file.uri
                }
            }

            if (copiedCount == 0) return@forEachIndexed

            writeDetailsJson(mangaDir, title)
            importedUrls += folderName
            successCount++
        }

        if (autoAddToLibrary) {
            errors += registerImportedLocalManga(importedUrls.distinct(), categoryId)
        }

        Result(
            successCount = successCount,
            errors = errors,
            importedUris = importedUris.distinct(),
        )
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(200)

    private fun uniqueFolderName(baseName: String): String {
        val safeBase = sanitizeFileName(baseName).ifBlank { "Imported PDF" }
        val suffix = "-" + UUID.randomUUID().toString().substring(0, 8)
        val trimmed = safeBase.take((200 - suffix.length).coerceAtLeast(1)).trimEnd(' ', '.', '_')
        return "$trimmed$suffix"
    }

    private fun copyPdf(
        context: Context,
        file: ImportFile,
        mangaDir: UniFile,
        destinationFileName: String,
        errors: MutableList<String>,
    ): Boolean {
        val destination = mangaDir.createFile(destinationFileName)
        if (destination == null) {
            errors += "Failed to create file: ${file.fileName}"
            return false
        }

        val input = context.contentResolver.openInputStream(file.uri)
        if (input == null) {
            errors += "Failed to read file: ${file.fileName}"
            return false
        }

        input.use { source -> destination.openOutputStream().use { target -> source.copyTo(target) } }
        return true
    }

    /** Legacy details.json is converted to ComicInfo.xml by LocalSource on refresh. */
    private fun writeDetailsJson(mangaDir: UniFile, title: String) {
        val detailsFile = mangaDir.createFile("details.json") ?: return
        val escaped = title.replace("\\", "\\\\").replace("\"", "\\\"")
        detailsFile.openOutputStream().use { it.write("{\"title\":\"$escaped\"}".toByteArray()) }
    }

    private suspend fun registerImportedLocalManga(
        importedUrls: List<String>,
        categoryId: Long?,
    ): List<String> {
        if (importedUrls.isEmpty()) return emptyList()

        val source = sourceManager.get(LOCAL_SOURCE_ID) ?: return listOf("Local source not found")
        val errors = mutableListOf<String>()

        importedUrls.forEach { url ->
            try {
                val existing = getMangaByUrlAndSourceId.await(url, LOCAL_SOURCE_ID)
                val manga = existing ?: run {
                    val placeholder = SourceManga.create().apply {
                        title = url
                        this.url = url
                    }
                    networkToLocalManga(placeholder.toDomainManga(LOCAL_SOURCE_ID, isNovel = false))
                }

                mangaRepository.update(
                    MangaUpdate(
                        id = manga.id,
                        favorite = true,
                        dateAdded = System.currentTimeMillis(),
                        isNovel = false,
                    ),
                )

                val update = source.getMangaUpdate(
                    manga.toSManga(),
                    emptyList(),
                    fetchDetails = true,
                    fetchChapters = true,
                )
                updateManga.awaitUpdateFromSource(manga, update.manga, manualFetch = true)
                syncChaptersWithSource.await(update.chapters, manga, source, manualFetch = true)

                val updated = mangaRepository.getMangaById(manga.id)
                getLibraryManga.addToLibrary(updated.id)
                getLibraryManga.applyMangaDetailUpdate(updated.id) { updated }

                if (categoryId != null && categoryId != 0L) {
                    setMangaCategories.await(manga.id, listOf(categoryId))
                }
            } catch (e: Exception) {
                errors += "$url: ${e.message}"
            }
        }

        return errors
    }

    private companion object {
        const val LOCAL_SOURCE_ID = 0L
    }
}
