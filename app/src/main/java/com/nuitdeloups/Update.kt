package com.nuitdeloups

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Mise à jour depuis la version « latest » publiée sur GitHub. */
object Update {
    private const val REPO = "BaptisteTrix/loupGarouGame"
    private const val RELEASE = "https://api.github.com/repos/$REPO/releases/tags/latest"
    private const val APK = "https://github.com/$REPO/releases/download/latest/NuitDeLoups.apk"

    /** Numéro de version écrit par le workflow dans les notes de la publication. */
    fun parseVersion(json: String): Long? =
        Regex("versionCode: (\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull()

    fun installedVersion(context: Context): Long =
        context.packageManager.getPackageInfo(context.packageName, 0).let {
            if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode
            else @Suppress("DEPRECATION") it.versionCode.toLong()
        }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        if (connection.responseCode != 200) {
            val code = connection.responseCode
            connection.disconnect()
            throw IOException("GitHub a répondu $code")
        }
        return connection
    }

    /** Appel réseau : à lancer hors du fil principal. */
    fun latestVersion(): Long {
        val json = open(RELEASE).inputStream.bufferedReader().use { it.readText() }
        return parseVersion(json) ?: throw IOException("Version publiée illisible")
    }

    /** Appel réseau : télécharge l'APK dans le cache et signale l'avancement en pourcentage. */
    fun download(context: Context, progress: (Int) -> Unit): File {
        val folder = File(context.cacheDir, "update").apply { mkdirs() }
        val target = File(folder, "NuitDeLoups.apk")
        val connection = open(APK)
        val total = connection.contentLengthLong
        var done = 0L
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    done += read
                    if (total > 0) progress((done * 100 / total).toInt())
                }
            }
        }
        if (total > 0 && done != total) throw IOException("Téléchargement incomplet")
        return target
    }

    /** Ouvre l'installateur d'Android, qui demande confirmation au joueur. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.update", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
