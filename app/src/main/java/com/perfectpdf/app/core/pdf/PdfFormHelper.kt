package com.perfectpdf.app.core.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class FormFieldKind {
    TEXT,
    CHECKBOX,
    RADIO,
    CHOICE
}

data class PdfFormField(
    val fullyQualifiedName: String,
    val label: String,
    val kind: FormFieldKind,
    val value: String,
    val isChecked: Boolean = false,
    val options: List<String> = emptyList(),
    val isReadOnly: Boolean = false
)

/**
 * Reads and updates standard interactive PDF AcroForm fields on-device via PdfBox.
 */
object PdfFormHelper {

    suspend fun loadFields(file: File): List<PdfFormField> = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            PDDocument.load(file).use { doc ->
                val acroForm = doc.documentCatalog?.acroForm ?: return@use emptyList()
                acroForm.fieldTree.mapNotNull { field ->
                    val name = field.fullyQualifiedName ?: return@mapNotNull null
                    val label = field.alternateFieldName?.takeIf { it.isNotBlank() } ?: name
                    when (field) {
                        is PDTextField -> PdfFormField(
                            fullyQualifiedName = name,
                            label = label,
                            kind = FormFieldKind.TEXT,
                            value = field.value ?: "",
                            isReadOnly = field.isReadOnly
                        )
                        is PDCheckBox -> PdfFormField(
                            fullyQualifiedName = name,
                            label = label,
                            kind = FormFieldKind.CHECKBOX,
                            value = field.value ?: "",
                            isChecked = field.isChecked,
                            isReadOnly = field.isReadOnly
                        )
                        is PDRadioButton -> PdfFormField(
                            fullyQualifiedName = name,
                            label = label,
                            kind = FormFieldKind.RADIO,
                            value = field.value ?: "",
                            options = field.onValues.toList(),
                            isReadOnly = field.isReadOnly
                        )
                        is PDChoice -> PdfFormField(
                            fullyQualifiedName = name,
                            label = label,
                            kind = FormFieldKind.CHOICE,
                            value = field.value.firstOrNull() ?: "",
                            options = field.options.orEmpty(),
                            isReadOnly = field.isReadOnly
                        )
                        else -> null
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveFields(file: File, updates: Map<String, String>): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) error("PDF file not found.")
            val tempFile = File(file.parentFile, "${file.nameWithoutExtension}_form_tmp.pdf")
            try {
                PDDocument.load(file).use { doc ->
                    val acroForm = doc.documentCatalog?.acroForm ?: return@use
                    acroForm.needAppearances = true
                    updates.forEach { (fieldName, newVal) ->
                        val field = acroForm.getField(fieldName) ?: return@forEach
                        if (field.isReadOnly) return@forEach
                        when (field) {
                            is PDTextField -> field.value = newVal
                            is PDCheckBox -> {
                                if (newVal.equals("true", ignoreCase = true) || newVal == "1") {
                                    field.check()
                                } else {
                                    field.unCheck()
                                }
                            }
                            is PDRadioButton -> {
                                if (newVal.isNotBlank()) field.value = newVal
                            }
                            is PDChoice -> {
                                field.setValue(newVal)
                            }
                        }
                    }
                    doc.save(tempFile)
                }
                if (!tempFile.copyTo(file, overwrite = true).exists()) {
                    error("Failed to save updated form.")
                }
            } finally {
                runCatching { tempFile.delete() }
            }
        }
    }
}
