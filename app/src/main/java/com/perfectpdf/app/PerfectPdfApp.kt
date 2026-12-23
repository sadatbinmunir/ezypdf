package com.perfectpdf.app

import android.app.Application
import com.perfectpdf.app.core.di.AppContainer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.launch

class PerfectPdfApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Required before any PdfBox-Android operation.
        PDFBoxResourceLoader.init(applicationContext)

        container = AppContainer(this)

        // Track cold-start session count purely on-device for future ad grace period (first 3 sessions).
        container.appScope.launch {
            container.adCooldownTracker.recordSessionStart()
        }
    }
}
