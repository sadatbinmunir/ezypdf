package com.perfectpdf.app.core.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object PdfSecurityEngine {

    /**
     * Encrypts a PDF using AES-256 with open (user) and owner passwords.
     */
    suspend fun encryptAes256(
        sourceFile: File,
        outputFile: File,
        userPassword: String,
        ownerPassword: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            if (userPassword.isEmpty() && ownerPassword.isEmpty()) {
                error("Enter at least an open or owner password.")
            }
            outputFile.parentFile?.mkdirs()

            val effectiveOwner = ownerPassword.ifEmpty { userPassword }
            PDDocument.load(sourceFile).use { doc ->
                val permissions = AccessPermission().apply {
                    setCanPrint(true)
                    setCanExtractContent(true)
                }
                val policy = StandardProtectionPolicy(effectiveOwner, userPassword, permissions).apply {
                    encryptionKeyLength = 256
                    setPreferAES(true)
                }
                doc.protect(policy)
                doc.save(outputFile)
            }
            outputFile
        }
    }

    /**
     * Permanently unlocks a password-protected PDF into an unencrypted copy.
     */
    suspend fun unlockPdf(
        sourceFile: File,
        outputFile: File,
        password: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF not found.")
            outputFile.parentFile?.mkdirs()
            try {
                PDDocument.load(sourceFile, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(outputFile)
                }
            } catch (_: InvalidPasswordException) {
                error("Incorrect password.")
            }
            outputFile
        }
    }
}
