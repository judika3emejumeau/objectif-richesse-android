package com.objectifrichesse.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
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
        val titre = "ASCENSION — rappel quotidien"
        val details = reflexion.texte + "\n\n" + reflexion.type + " : " + reflexion.source + " — " + reflexion.auteur
        val sonPersonnalise = inputData.getString("son_rappel_uri")?.let(Uri::parse)
        val son = sonPersonnalise ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val identifiantSon = son?.toString()?.hashCode()?.toUInt()?.toString(16) ?: "defaut"
        val channelId = "ascension_rappel_$identifiantSon"
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attributsAudio = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val canal = NotificationChannel(channelId, "Rappels ASCENSION", NotificationManager.IMPORTANCE_DEFAULT)
            canal.description = "Son du rappel quotidien de discipline"
            canal.setSound(son, attributsAudio)
            manager.createNotificationChannel(canal)
        }

        val constructeur = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(titre)
            .setContentText(reflexion.texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) constructeur.setSound(son)
        return try {
            NotificationManagerCompat.from(applicationContext).notify(1001, constructeur.build())
            Result.success()
        } catch (_: SecurityException) {
            Result.success()
        }
    }
}
