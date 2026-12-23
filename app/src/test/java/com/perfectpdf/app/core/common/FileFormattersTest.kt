package com.perfectpdf.app.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class FileFormattersTest {

    @Test
    fun `formats file sizes cleanly`() {
        assertEquals("0 B", FileFormatters.formatFileSize(0))
        assertEquals("512 B", FileFormatters.formatFileSize(512))
        assertEquals("1.0 KB", FileFormatters.formatFileSize(1024))
        assertEquals("2.5 MB", FileFormatters.formatFileSize((2.5 * 1024 * 1024).toLong()))
        assertEquals("250 MB", FileFormatters.formatFileSize(250L * 1024L * 1024L))
    }

    @Test
    fun `sanitizes unsafe filenames and ensures pdf extension`() {
        assertEquals("Report_2026_Q1.pdf", FileFormatters.ensurePdfExtension("Report/2026:Q1"))
        assertEquals("notes.PDF", FileFormatters.ensurePdfExtension("notes.PDF"))
        assertEquals("Document.pdf", FileFormatters.ensurePdfExtension("   ///  "))
    }

    @Test
    fun `sanitizes FTS4 query tokens`() {
        assertEquals("", FileFormatters.sanitizeFtsQuery("   "))
        assertEquals("invoice* 2026* A*", FileFormatters.sanitizeFtsQuery("""invoice "2026"-A"""))
        assertEquals("", FileFormatters.sanitizeFtsQuery("\"*():"))
    }
}
