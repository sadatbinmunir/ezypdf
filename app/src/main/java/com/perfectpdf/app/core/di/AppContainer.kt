package com.perfectpdf.app.core.di

import android.content.Context
import com.perfectpdf.app.core.common.DefaultDispatcherProvider
import com.perfectpdf.app.core.common.DispatcherProvider
import com.perfectpdf.app.core.data.datastore.PreferencesRepository
import com.perfectpdf.app.core.data.datastore.perfectPdfDataStore
import com.perfectpdf.app.core.data.db.PerfectPdfDatabase
import com.perfectpdf.app.core.data.files.DocumentStorageManager
import com.perfectpdf.app.core.data.repository.DocumentRepository
import com.perfectpdf.app.core.monetization.AdCooldownStore
import com.perfectpdf.app.core.monetization.AdCooldownTracker
import com.perfectpdf.app.core.monetization.AdManager
import com.perfectpdf.app.core.monetization.EntitlementManager
import com.perfectpdf.app.core.monetization.NoOpAdManager
import com.perfectpdf.app.core.pdf.PdfBitmapCache
import com.perfectpdf.app.core.scanner.ScannerSessionHolder
import com.perfectpdf.app.core.security.AppLockController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Manual Dependency Injection container for EZYpdfeasypdf.
 * Swapping NoOpAdManager -> AdMobAdManager in Phase 3 requires changing ONLY the `adManager` line below.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val dispatchers: DispatcherProvider = DefaultDispatcherProvider
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatchers.io)

    val database: PerfectPdfDatabase = PerfectPdfDatabase.create(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext.perfectPdfDataStore)
    val storageManager: DocumentStorageManager = DocumentStorageManager(appContext, dispatchers)
    val pdfBitmapCache: PdfBitmapCache = PdfBitmapCache()
    val scannerSessionHolder: ScannerSessionHolder = ScannerSessionHolder(appContext)
    val appLockController: AppLockController = AppLockController()

    val documentRepository: DocumentRepository = DocumentRepository(
        documentDao = database.documentDao(),
        folderDao = database.folderDao(),
        bookmarkDao = database.bookmarkDao(),
        ocrDao = database.ocrDao(),
        signatureDao = database.signatureDao(),
        annotationDao = database.annotationDao(),
        storageManager = storageManager
    )

    val entitlementManager: EntitlementManager = EntitlementManager(initialPremium = false)

    private val adCooldownStore: AdCooldownStore = object : AdCooldownStore {
        override val sessionCount: Flow<Int> =
            preferencesRepository.preferencesFlow.map { it.adSessionCount }

        override val lastInterstitialMs: Flow<Long> =
            preferencesRepository.preferencesFlow.map { it.adLastInterstitialMs }

        override suspend fun incrementSessionCount(): Int =
            preferencesRepository.incrementSessionCount()

        override suspend fun setLastInterstitialMs(timestampMs: Long) {
            preferencesRepository.setLastInterstitialTimestamp(timestampMs)
        }
    }

    val adCooldownTracker: AdCooldownTracker = AdCooldownTracker(store = adCooldownStore)

    // Phase 1 & 2 binding: strictly NoOp (0.dp banner, instant callbacks, zero network).
    val adManager: AdManager = NoOpAdManager(
        cooldownTracker = adCooldownTracker,
        entitlementManager = entitlementManager,
        scope = appScope
    )
}
