package com.objectifrichesse.app

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val ANNONCES_CACHE_KEY = stringPreferencesKey("annonces_distantes_cache")

internal data class AnnonceDistante(
    val id: String,
    val titre: String,
    val message: String
)

internal object GestionContenuDistant {
    private const val URL_CONTENU =
        "https://uhvfiixnrlgngfzuiejq.supabase.co/functions/v1/ascension-public"

    suspend fun chargerAnnonces(context: Context): List<AnnonceDistante> = withContext(Dispatchers.IO) {
        val preferences = context.dataStore.data.first()
        val cache = preferences[ANNONCES_CACHE_KEY].orEmpty()

        try {
            val connexion = (URL(URL_CONTENU).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("apikey", AnalyticsManager.clePublique())
            }
            val json = try {
                if (connexion.responseCode !in 200..299) {
                    throw java.io.IOException("Le serveur de contenu a répondu HTTP ${connexion.responseCode}.")
                }
                val contenu = connexion.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                JSONObject(contenu)
            } finally {
                connexion.disconnect()
            }

            val annonces = json.optJSONArray("announcements") ?: JSONArray()
            context.dataStore.edit { it[ANNONCES_CACHE_KEY] = annonces.toString() }
            convertirAnnonces(annonces)
        } catch (_: Exception) {
            if (cache.isBlank()) emptyList() else convertirAnnonces(JSONArray(cache))
        }
    }

    private fun convertirAnnonces(annonces: JSONArray): List<AnnonceDistante> = buildList {
        for (index in 0 until annonces.length()) {
            val annonce = annonces.optJSONObject(index) ?: continue
            val titre = annonce.optString("title").trim()
            val message = annonce.optString("message").trim()
            if (titre.isNotBlank() && message.isNotBlank()) {
                add(AnnonceDistante(annonce.optString("id"), titre, message))
            }
        }
    }
}
