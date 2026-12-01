package com.objectifrichesse.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal data class AnnonceDistante(
    val id: String,
    val titre: String,
    val message: String
)

internal object GestionContenuDistant {
    private const val URL_CONTENU =
        "https://uhvfiixnrlgngfzuiejq.supabase.co/functions/v1/ascension-public"

    suspend fun chargerAnnonces(): List<AnnonceDistante> = withContext(Dispatchers.IO) {
        val connexion = (URL(URL_CONTENU).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("apikey", AnalyticsManager.clePublique())
        }
        try {
            if (connexion.responseCode !in 200..299) {
                throw IOException("Le serveur de contenu a répondu HTTP ${connexion.responseCode}.")
            }
            val contenu = connexion.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val annonces = org.json.JSONObject(contenu).optJSONArray("announcements") ?: JSONArray()
            buildList {
                for (index in 0 until annonces.length()) {
                    val annonce = annonces.optJSONObject(index) ?: continue
                    val titre = annonce.optString("title").trim()
                    val message = annonce.optString("message").trim()
                    if (titre.isNotBlank() && message.isNotBlank()) {
                        add(AnnonceDistante(annonce.optString("id"), titre, message))
                    }
                }
            }
        } finally {
            connexion.disconnect()
        }
    }
}
