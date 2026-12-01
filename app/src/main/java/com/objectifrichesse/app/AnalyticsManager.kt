package com.objectifrichesse.app

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

internal val ANALYTICS_ENABLED_KEY = booleanPreferencesKey("statistiques_anonymes_activees")
private val ANALYTICS_INSTALLATION_ID_KEY = stringPreferencesKey("statistiques_identifiant_installation")
private val ANALYTICS_QUEUE_KEY = stringSetPreferencesKey("statistiques_file_evenements")

object AnalyticsManager {
    private const val URL_COLLECTE = "https://uhvfiixnrlgngfzuiejq.supabase.co/functions/v1/ascension-ingest"
    private const val CLE_PUBLIQUE = "sb_publishable_rr_plYslhxlO1KIy4XnimQ_L_Sy47nQ"
    private const val NOM_TRAVAIL = "ascension_analytics_sync"

    suspend fun definirActivation(context: Context, active: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ANALYTICS_ENABLED_KEY] = active
            if (active && preferences[ANALYTICS_INSTALLATION_ID_KEY].isNullOrBlank()) {
                preferences[ANALYTICS_INSTALLATION_ID_KEY] = UUID.randomUUID().toString()
            }
            if (!active) preferences[ANALYTICS_QUEUE_KEY] = emptySet()
        }
        if (active) programmerSynchronisation(context)
        else WorkManager.getInstance(context).cancelUniqueWork(NOM_TRAVAIL)
    }

    suspend fun enregistrer(
        context: Context,
        nom: String,
        contentId: String? = null,
        featureKey: String? = null
    ) {
        val preferences = context.dataStore.data.first()
        if (preferences[ANALYTICS_ENABLED_KEY] != true) return

        val identifiant = preferences[ANALYTICS_INSTALLATION_ID_KEY]
            ?: UUID.randomUUID().toString().also { genere ->
                context.dataStore.edit { it[ANALYTICS_INSTALLATION_ID_KEY] = genere }
            }

        val horodatage = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

        val evenement = JSONObject()
            .put("name", nom)
            .put("occurredAt", horodatage)
        if (!contentId.isNullOrBlank()) evenement.put("contentId", contentId.take(120))
        if (!featureKey.isNullOrBlank()) evenement.put("featureKey", featureKey.take(80))

        context.dataStore.edit { prefs ->
            val file = (prefs[ANALYTICS_QUEUE_KEY] ?: emptySet()).toMutableSet()
            file.add(evenement.toString())
            while (file.size > 250) file.remove(file.first())
            prefs[ANALYTICS_QUEUE_KEY] = file
        }
        programmerSynchronisation(context)
    }

    private fun programmerSynchronisation(context: Context) {
        val contraintes = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val travail = OneTimeWorkRequestBuilder<AnalyticsWorker>()
            .setConstraints(contraintes)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            NOM_TRAVAIL,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            travail
        )
    }

    internal fun urlCollecte() = URL_COLLECTE
    internal fun clePublique() = CLE_PUBLIQUE
}

class AnalyticsWorker(
    contexte: Context,
    parametres: WorkerParameters
) : CoroutineWorker(contexte, parametres) {

    override suspend fun doWork(): Result {
        return try {
            repeat(5) {
                val preferences = applicationContext.dataStore.data.first()
                if (preferences[ANALYTICS_ENABLED_KEY] != true) return Result.success()

                val identifiant = preferences[ANALYTICS_INSTALLATION_ID_KEY] ?: return Result.success()
                val file = preferences[ANALYTICS_QUEUE_KEY] ?: emptySet()
                if (file.isEmpty()) return Result.success()

                val lot = file.sortedBy { JSONObject(it).optString("occurredAt") }.take(50)
                val evenements = JSONArray()
                lot.forEach { evenements.put(JSONObject(it)) }

                val versionInstallee = applicationContext.packageManager
                    .getPackageInfo(applicationContext.packageName, 0)
                    .versionName ?: "unknown"
                val corps = JSONObject().apply {
                    put("installationId", identifiant)
                    put("appVersion", versionInstallee)
                    put("events", evenements)
                }

                val connexion = (URL(AnalyticsManager.urlCollecte()).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12000
                    readTimeout = 12000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("apikey", AnalyticsManager.clePublique())
                }

                val code: Int
                try {
                    connexion.outputStream.use { it.write(corps.toString().toByteArray(Charsets.UTF_8)) }
                    code = connexion.responseCode
                    val flux = if (code in 200..299) connexion.inputStream else connexion.errorStream
                    flux?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                } finally {
                    connexion.disconnect()
                }

                if (code == 429 || code >= 500) return Result.retry()
                if (code !in 200..299) {
                    retirerDuLot(lot)
                    return Result.success()
                }
                retirerDuLot(lot)
            }
            val reste = applicationContext.dataStore.data.first()[ANALYTICS_QUEUE_KEY].orEmpty()
            if (reste.isNotEmpty()) programmerSuite()
            Result.success()
        } catch (_: IOException) {
            Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private suspend fun retirerDuLot(lot: List<String>) {
        applicationContext.dataStore.edit { preferences ->
            val file = (preferences[ANALYTICS_QUEUE_KEY] ?: emptySet()).toMutableSet()
            file.removeAll(lot.toSet())
            preferences[ANALYTICS_QUEUE_KEY] = file
        }
    }

    private fun programmerSuite() {
        val contraintes = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val travail = OneTimeWorkRequestBuilder<AnalyticsWorker>().setConstraints(contraintes).build()
        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            "ascension_analytics_sync",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            travail
        )
    }
}
