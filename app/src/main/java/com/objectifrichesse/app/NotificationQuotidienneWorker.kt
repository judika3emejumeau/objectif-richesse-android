package com.objectifrichesse.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.util.Calendar

private val Context.preferences by preferencesDataStore(name = "objectif_richesse")
private val TITRE_PERSONNEL_WORKER = stringPreferencesKey("titre_personnel")

class NotificationQuotidienneWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val index = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % BibliothequeReflexions.toutes.size
        val reflexion = BibliothequeReflexions.toutes[index]
        val titre = applicationContext.preferences.data.first()[TITRE_PERSONNEL_WORKER]?.takeIf { it.isNotBlank() } ?: "Ton rendez-vous quotidien"
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "reflexion_quotidienne"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "Réflexion quotidienne", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val details = reflexion.texte + "\n\n" + reflexion.type + " : " + reflexion.source + " — " + reflexion.auteur
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(titre)
            .setContentText(reflexion.texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(applicationContext).notify(1001, notification)
            Result.success()
        } catch (_: SecurityException) { Result.success() }
    }
}