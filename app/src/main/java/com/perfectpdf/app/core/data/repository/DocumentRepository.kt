package com.perfectpdf.app.core.data.repository

import android.net.Uri
import com.perfectpdf.app.core.common.FileFormatters
import com.perfectpdf.app.core.data.db.dao.AnnotationDao
import com.perfectpdf.app.core.data.db.dao.BookmarkDao
import com.perfectpdf.app.core.data.db.dao.DocumentDao
import com.perfectpdf.app.core.data.db.dao.FolderDao
import com.perfectpdf.app.core.data.db.dao.OcrDao
import com.perfectpdf.app.core.data.db.dao.SignatureDao
import com.perfectpdf.app.core.data.db.entity.AnnotationEntity
import com.perfectpdf.app.core.data.db.entity.BookmarkEntity
import com.perfectpdf.app.core.data.db.entity.DocumentEntity
import com.perfectpdf.app.core.data.db.entity.FolderEntity
import com.perfectpdf.app.core.data.db.entity.OcrPageTextEntity
import com.perfectpdf.app.core.data.db.entity.SignatureEntity
import com.perfectpdf.app.core.data.files.DocumentStorageManager
import com.perfectpdf.app.core.data.files.ImportedPdfMetadata
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class DocumentRepository(
    private val documentDao: DocumentDao,
    private val folderDao: FolderDao,
    private val bookmarkDao: BookmarkDao,
    private val ocrDao: OcrDao,
    private val signatureDao: SignatureDao,
    private val annotationDao: AnnotationDao,
    private val storageManager: DocumentStorageManager
) {
    fun observeAllDocuments(): Flow<List<DocumentEntity>> = documentDao.observeAll()
    fun observeRecentDocuments(): Flow<List<DocumentEntity>> = documentDao.observeRecent()
    fun observeFavoriteDocuments(): Flow<List<DocumentEntity>> = documentDao.observeFavorites()
    fun observeDocumentsInFolder(folderId: Long): Flow<List<DocumentEntity>> = documentDao.observeByFolder(folderId)
    fun observeDocumentById(id: Long): Flow<DocumentEntity?> = documentDao.observeById(id)
    fun observeFolders(): Flow<List<FolderEntity>> = folderDao.observeAll()

    fun observeOcrMatchingDocumentIds(rawQuery: String): Flow<List<Long>> {
        val ftsQuery = FileFormatters.sanitizeFtsQuery(rawQuery)
        if (ftsQuery.isEmpty()) return flowOf(emptyList())
        return ocrDao.observeMatchingDocumentIds(ftsQuery)
    }

    suspend fun getById(id: Long): DocumentEntity? = documentDao.getById(id)

    suspend fun importPdf(uri: Uri, folderId: Long? = null): Result<DocumentEntity> {
        return storageManager.importPdfFromUri(uri).mapCatching { meta ->
            insertImportedDocument(meta, sourceUri = uri.toString(), folderId = folderId)
        }
    }

    suspend fun registerExistingPdfFile(
        pdfFile: java.io.File,
        displayName: String,
        folderId: Long? = null
    ): Result<DocumentEntity> = runCatching {
        val meta = storageManager.inspectAndGenerateThumbnail(
            pdfFile,
            FileFormatters.ensurePdfExtension(displayName)
        )
        insertImportedDocument(meta, sourceUri = null, folderId = folderId)
    }

    suspend fun createPdfFromImages(
        imageUris: List<Uri>,
        title: String = "Scanned_${System.currentTimeMillis()}.pdf",
        folderId: Long? = null
    ): Result<DocumentEntity> {
        return storageManager.createPdfFromImages(imageUris, title).mapCatching { meta ->
            insertImportedDocument(meta, sourceUri = null, folderId = folderId)
        }
    }

    suspend fun renameDocument(id: Long, newName: String) {
        val safeName = FileFormatters.ensurePdfExtension(newName)
        documentDao.rename(id, safeName)
    }

    suspend fun toggleFavorite(document: DocumentEntity) {
        documentDao.setFavorite(document.id, !document.isFavorite)
    }

    suspend fun moveDocumentsToFolder(ids: List<Long>, folderId: Long?) {
        if (ids.isEmpty()) return
        documentDao.moveToFolder(ids, folderId)
    }

    suspend fun deleteDocuments(ids: List<Long>) {
        if (ids.isEmpty()) return
        val docs = documentDao.getByIds(ids)
        documentDao.deleteByIds(ids)
        docs.forEach { doc ->
            storageManager.deleteLocalFiles(doc.localPath, doc.thumbnailPath)
        }
    }

    suspend fun createFolder(name: String, parentId: Long? = null): Result<Long> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Folder name cannot be empty." }
        folderDao.insert(FolderEntity(name = trimmed, parentId = parentId))
    }

    suspend fun deleteFolder(folder: FolderEntity) {
        folderDao.delete(folder)
    }

    suspend fun recordOpened(documentId: Long, lastReadPage: Int) {
        documentDao.updateReadingProgress(documentId, lastReadPage, System.currentTimeMillis())
    }

    fun observeBookmarks(documentId: Long): Flow<List<BookmarkEntity>> =
        bookmarkDao.observeForDocument(documentId)

    suspend fun addBookmark(documentId: Long, pageIndex: Int, label: String) {
        val cleanLabel = label.trim().ifEmpty { "Page ${pageIndex + 1}" }
        bookmarkDao.upsert(BookmarkEntity(documentId = documentId, pageIndex = pageIndex, label = cleanLabel))
    }

    suspend fun removeBookmarkByPage(documentId: Long, pageIndex: Int) {
        bookmarkDao.deleteByPage(documentId, pageIndex)
    }

    suspend fun removeBookmarkById(bookmarkId: Long) {
        bookmarkDao.deleteById(bookmarkId)
    }

    fun observeSignatures(): Flow<List<SignatureEntity>> = signatureDao.observeAll()

    suspend fun insertSignature(signature: SignatureEntity): Long = signatureDao.insert(signature)

    suspend fun deleteSignature(signature: SignatureEntity) {
        signatureDao.deleteById(signature.id)
        runCatching { java.io.File(signature.imagePath).delete() }
    }

    fun observeUnflattenedAnnotations(documentId: Long): Flow<List<AnnotationEntity>> =
        annotationDao.observeUnflattenedForDocument(documentId)

    suspend fun replaceUnflattenedAnnotations(
        documentId: Long,
        annotations: List<AnnotationEntity>
    ) {
        annotationDao.deleteUnflattenedForDocument(documentId)
        annotations.forEach { annotationDao.insert(it.copy(id = 0L, isFlattened = false)) }
    }

    suspend fun markAllAnnotationsFlattened(documentId: Long) {
        annotationDao.markAllFlattened(documentId)
    }

    suspend fun saveOcrIndex(documentId: Long, pages: List<Pair<Int, String>>) {
        val entities = pages.map { (pageIdx, text) ->
            OcrPageTextEntity(documentId = documentId, pageIndex = pageIdx, text = text)
        }
        ocrDao.deleteForDocument(documentId)
        ocrDao.upsertPages(entities)
        documentDao.setOcrIndexed(documentId, indexed = entities.any { it.text.isNotBlank() })
    }

    suspend fun getOcrPages(documentId: Long): List<OcrPageTextEntity> =
        ocrDao.getPagesForDocument(documentId)

    private suspend fun insertImportedDocument(
        meta: ImportedPdfMetadata,
        sourceUri: String?,
        folderId: Long?
    ): DocumentEntity {
        val now = System.currentTimeMillis()
        val entity = DocumentEntity(
            displayName = meta.displayName,
            localPath = meta.localPath,
            sourceUri = sourceUri,
            thumbnailPath = meta.thumbnailPath,
            folderId = folderId,
            fileSizeBytes = meta.fileSizeBytes,
            pageCount = meta.pageCount,
            isEncrypted = meta.isEncrypted,
            lastOpenedAt = now,
            createdAt = now,
            updatedAt = now
        )
        val id = documentDao.insert(entity)
        return entity.copy(id = id)
    }
}
