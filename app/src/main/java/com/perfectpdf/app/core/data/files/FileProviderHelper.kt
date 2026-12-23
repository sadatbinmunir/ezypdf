package com.perfectpdf.app.core.data.files

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object FileProviderHelper {

    fun authority(context: Context): String = "${context.packageName}.fileprovider"

    fun sharePdfs(context: Context, files: List<Pair<File, String>>) {
        val valid = files.filter { it.first.exists() }
        if (valid.isEmpty()) return

        val uris = ArrayList(
            valid.map { (file, _) ->
                FileProvider.getUriForFile(context, authority(context), file)
            }
        )

        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_TITLE, valid.first().second)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "application/pdf"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(intent, "Share PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
