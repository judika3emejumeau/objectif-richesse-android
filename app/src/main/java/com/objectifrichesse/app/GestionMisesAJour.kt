package com.objectifrichesse.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.content.pm.PackageInfo
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.IOException

data class MiseAJourDisponible(
    val versionName: String,
    val versionCode: Long,
    val apkUrl: String,
    val notes: String
)

object GestionMisesAJour {
    private const val URL_METADONNEES =
        "https://github.com/judika3emejumeau/objectif-richesse-android/releases/latest/download/latest.json"

    suspend fun verifier(context: Context): MiseAJourDisponible? = withContext(Dispatchers.IO) {
        val connexion = (URL(URL_METADONNEES).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
            instanceFollowRedirects = true
        }
        try {
            if (connexion.responseCode !in 200..299) {
                throw IOException("Le serveur de versions a répondu HTTP ${connexion.responseCode}.")
            }
            val contenu = connexion.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(contenu)
            val versionCode = json.getLong("versionCode")
            val versionName = json.getString("versionName")
            val apkUrl = json.getString("apkUrl")
            val notes = json.optString("releaseNotes", "Améliorations et corrections.")
            require(apkUrl.startsWith("https://github.com/")) { "Adresse de mise à jour non autorisée." }

            val paquet = context.packageManager.getPackageInfo(context.packageName, 0)
            val versionInstallee = if (Build.VERSION.SDK_INT >= 28) {
                paquet.longVersionCode
            } else {
                versionLegacy(paquet)
            }
            if (versionCode > versionInstallee) MiseAJourDisponible(versionName, versionCode, apkUrl, notes) else null
        } finally {
            connexion.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private fun versionLegacy(paquet: android.content.pm.PackageInfo): Long =
        paquet.versionCode.toLong()

    fun telecharger(context: Context, miseAJour: MiseAJourDisponible): Long {
        val requete = DownloadManager.Request(Uri.parse(miseAJour.apkUrl))
            .setTitle("Objectif Richesse ${miseAJour.versionName}")
            .setDescription("Téléchargement de la nouvelle version")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                "objectif-richesse-${miseAJour.versionName}.apk"
            )
        val gestionnaire = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return gestionnaire.enqueue(requete)
    }

    fun uriTelecharge(context: Context, identifiant: Long): Uri? {
        val gestionnaire = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return gestionnaire.getUriForDownloadedFile(identifiant)
    }
}
