package com.objectifrichesse.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.util.Calendar


class NotificationQuotidienneWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val jour = Calendar.getInstance()
        val index = (jour.get(Calendar.DAY_OF_YEAR) + jour.get(Calendar.YEAR) * 366) % BibliothequeReflexions.toutes.size
        val reflexion = BibliothequeReflexions.toutes[index]
        val titre = "Ta réflexion du jour"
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