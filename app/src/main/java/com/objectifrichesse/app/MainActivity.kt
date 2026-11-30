package com.objectifrichesse.app

import android.Manifest
import android.app.DownloadManager
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

private val ComponentActivity.dataStore by preferencesDataStore(name = "objectif_richesse")
private val NOTIFICATIONS_KEY = booleanPreferencesKey("notifications_actives")
private val HEURE_NOTIFICATION_KEY = intPreferencesKey("heure_notification")
private val MINUTE_NOTIFICATION_KEY = intPreferencesKey("minute_notification")
private val CONSENTEMENT_LEGAL_KEY = booleanPreferencesKey("consentement_legal")
private val Nuit = Color(0xFF101A2B)
private val Or = Color(0xFFE6B85C)
private val Creme = Color(0xFFF4F0E7)
private val TexteSecondaire = Color(0xFFB7C1CF)

class MainActivity : ComponentActivity() {
    private var identifiantTelechargement = -1L
    private var uriApkTelecharge: Uri? = null

    private val receptionTelechargement = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val identifiant = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (identifiant != identifiantTelechargement) return
            uriApkTelecharge = GestionMisesAJour.uriTelecharge(this@MainActivity, identifiant)
            if (uriApkTelecharge != null) ouvrirInstallationApk()
        }
    }

    private val demandeNotification = registerForActivityResult(ActivityResultContracts.RequestPermission()) { autorise ->
        if (autorise) enregistrerActivationNotifications()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            receptionTelechargement,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        setContent {
            var etatMiseAJour by remember { mutableStateOf("Aucune vérification effectuée.") }
            val preferences by dataStore.data.collectAsState(initial = androidx.datastore.preferences.core.emptyPreferences())
            val notificationsActives = preferences[NOTIFICATIONS_KEY] ?: false
            val consentementAccepte = preferences[CONSENTEMENT_LEGAL_KEY] ?: false
            val heureNotification = preferences[HEURE_NOTIFICATION_KEY] ?: 8
            val minuteNotification = preferences[MINUTE_NOTIFICATION_KEY] ?: 0
            MaterialTheme(colorScheme = darkColorScheme(
                background = Nuit, surface = Color(0xFF1B2A41), primary = Or,
                onPrimary = Nuit, onBackground = Creme, onSurface = Creme
            )) {
                if (!consentementAccepte) {
                    EcranConsentement(
                        accepter = {
                            lifecycleScope.launch {
                                dataStore.edit { it[CONSENTEMENT_LEGAL_KEY] = true }
                            }
                        }
                    )
                } else EcranAccueil(
                    notificationsActives = notificationsActives,
                    activerNotifications = { demanderAutorisationNotifications() },
                    desactiverNotifications = { supprimerNotifications() },
                    heureNotification = heureNotification,
                    minuteNotification = minuteNotification,
                    choisirHeureNotification = { afficherChoixHeure(heureNotification, minuteNotification) },
                    verifierMiseAJour = {
                        lifecycleScope.launch {
                            etatMiseAJour = "Recherche d'une nouvelle version…"
                            try {
                                val disponible = GestionMisesAJour.verifier(this@MainActivity)
                                if (disponible == null) {
                                    etatMiseAJour = "Tu utilises déjà la dernière version."
                                } else {
                                    etatMiseAJour = "Version ${disponible.versionName} disponible. Téléchargement en cours…"
                                    identifiantTelechargement = GestionMisesAJour.telecharger(this@MainActivity, disponible)
                                }
                            } catch (erreur: Exception) {
                                etatMiseAJour = "Vérification impossible. Réessaie avec une connexion Internet."
                            }
                        }
                    },
                    etatMiseAJour = etatMiseAJour
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.canRequestPackageInstalls() && uriApkTelecharge != null
        ) {
            ouvrirInstallationApk()
        }
    }

    override fun onDestroy() {
        unregisterReceiver(receptionTelechargement)
        super.onDestroy()
    }

    private fun ouvrirInstallationApk() {
        val uri = uriApkTelecharge ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        uriApkTelecharge = null
        val installation = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(installation)
    }

    private fun demanderAutorisationNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            demandeNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            enregistrerActivationNotifications()
        }
    }

    private fun enregistrerActivationNotifications() {
        lifecycleScope.launch {
            dataStore.edit {
                it[NOTIFICATIONS_KEY] = true
                if (it[HEURE_NOTIFICATION_KEY] == null) it[HEURE_NOTIFICATION_KEY] = 8
                if (it[MINUTE_NOTIFICATION_KEY] == null) it[MINUTE_NOTIFICATION_KEY] = 0
            }
            val prefs = dataStore.data.first()
            programmerNotifications(prefs[HEURE_NOTIFICATION_KEY] ?: 8, prefs[MINUTE_NOTIFICATION_KEY] ?: 0)
        }
    }

    private fun supprimerNotifications() {
        lifecycleScope.launch {
            dataStore.edit { it[NOTIFICATIONS_KEY] = false }
            WorkManager.getInstance(this@MainActivity).cancelUniqueWork("citation_quotidienne")
        }
    }

    private fun afficherChoixHeure(heureActuelle: Int, minuteActuelle: Int) {
        TimePickerDialog(this, { _, heure, minute ->
            lifecycleScope.launch {
                dataStore.edit {
                    it[HEURE_NOTIFICATION_KEY] = heure
                    it[MINUTE_NOTIFICATION_KEY] = minute
                }
                if (dataStore.data.map { it[NOTIFICATIONS_KEY] ?: false }.first()) {
                    programmerNotifications(heure, minute)
                }
            }
        }, heureActuelle, minuteActuelle, true).show()
    }

    private fun programmerNotifications(heure: Int, minute: Int) {
        val maintenant = Calendar.getInstance()
        val prochain = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, heure)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= maintenant.timeInMillis) add(Calendar.DAY_OF_YEAR, 1)
        }
        val delai = (prochain.timeInMillis - maintenant.timeInMillis).coerceAtLeast(0L)
        val travail = PeriodicWorkRequestBuilder<NotificationQuotidienneWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delai, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "citation_quotidienne", ExistingPeriodicWorkPolicy.UPDATE, travail
        )
    }
}

@Composable
private fun EcranConsentement(accepter: () -> Unit) {
    var basDuTexteLu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize()
            .background(Nuit)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text("OBJECTIF RICHESSE", color = Or, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(24.dp))
        Text("Conditions d’utilisation et confidentialité", color = Creme, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 31.sp)
        Spacer(Modifier.height(18.dp))
        Text("Avant d’utiliser l’application, prends connaissance des informations suivantes.", color = TexteSecondaire, fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))
        Text("1. Nature du contenu", color = Or, fontWeight = FontWeight.SemiBold)
        Text("Objectif Richesse propose des réflexions éducatives sur l’organisation financière, l’apprentissage et la discipline. Ces contenus ne constituent ni un conseil financier personnalisé, ni une promesse de gain, ni une recommandation d’investissement.", color = Creme, fontSize = 14.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(16.dp))
        Text("2. Utilisation de l’application", color = Or, fontWeight = FontWeight.SemiBold)
        Text("Tu restes responsable de tes décisions financières. Vérifie les informations importantes auprès de sources fiables et ne prends pas de risque que tu ne comprends pas.", color = Creme, fontSize = 14.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(16.dp))
        Text("3. Données et confidentialité", color = Or, fontWeight = FontWeight.SemiBold)
        Text("Cette version ne demande pas de compte et ne collecte pas de profil personnel. Tes préférences, notamment l’activation et l’heure des notifications, sont conservées localement sur ton téléphone. La vérification des mises à jour contacte GitHub pour récupérer les informations de version et le fichier APK. Les notifications sont facultatives et peuvent être désactivées dans les paramètres.", color = Creme, fontSize = 14.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(16.dp))
        Text("4. Mises à jour et disponibilité", color = Or, fontWeight = FontWeight.SemiBold)
        Text("L’application peut être modifiée ou mise à jour. L’installation d’une mise à jour téléchargée nécessite ta confirmation dans Android. Une connexion Internet est nécessaire pour vérifier et télécharger les versions.", color = Creme, fontSize = 14.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = basDuTexteLu, onCheckedChange = { basDuTexteLu = it })
            Text("J’ai lu et j’accepte ces conditions.", color = Creme, fontSize = 13.sp)
        }
        Button(
            onClick = accepter,
            enabled = basDuTexteLu,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Or, contentColor = Nuit)
        ) {
            Text("Continuer", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text("Tu peux consulter ces informations avant d’utiliser les fonctions principales de l’application.", color = TexteSecondaire, fontSize = 11.sp)
    }
}

@Composable
private fun EcranAccueil(
    notificationsActives: Boolean,
    activerNotifications: () -> Unit,
    desactiverNotifications: () -> Unit,
    heureNotification: Int,
    minuteNotification: Int,
    choisirHeureNotification: () -> Unit,
    verifierMiseAJour: () -> Unit,
    etatMiseAJour: String
) {
    var ouvrirParametres by remember { mutableStateOf(false) }
    var afficherBibliotheque by remember { mutableStateOf(false) }
    var rechercheBibliotheque by remember { mutableStateOf("") }
    val resultatsBibliotheque = BibliothequeReflexions.toutes.filter { reflexion ->
        val terme = rechercheBibliotheque.trim()
        terme.isEmpty() || reflexion.texte.contains(terme, ignoreCase = true) || reflexion.source.contains(terme, ignoreCase = true) || reflexion.auteur.contains(terme, ignoreCase = true)
    }
    val calendrier = Calendar.getInstance()
    val indexCitation = (calendrier.get(Calendar.DAY_OF_YEAR) + calendrier.get(Calendar.YEAR) * 366) % BibliothequeReflexions.toutes.size
    val citation = BibliothequeReflexions.toutes[indexCitation]

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Nuit, Color(0xFF172943), Nuit))
        )
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).background(Or.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Or, modifier = Modifier.size(25.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("OBJECTIF", color = TexteSecondaire, fontSize = 10.sp, letterSpacing = 2.sp)
                    Text("RICHESSE", color = Creme, fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = 2.sp)
                }
                IconButton(onClick = { ouvrirParametres = true }) {
                    Icon(Icons.Default.Settings, contentDescription = "Paramètres", tint = TexteSecondaire)
                }
            }

            Spacer(Modifier.height(46.dp))
            Text(
                "TOI AUSSI, TU PEUX\nDEVENIR RICHE",
                color = Or,
                fontSize = 29.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Avance avec rigueur.",
                color = Creme,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(38.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF17243A)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 21.dp, vertical = 24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Or)
                        Spacer(Modifier.width(9.dp))
                        Text(
                            "LA CITATION DU JOUR",
                            color = Or,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "« " + citation.texte + " »",
                        color = Creme,
                        fontSize = 19.sp,
                        lineHeight = 29.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(22.dp))
                    HorizontalDivider(color = Creme.copy(alpha = 0.12f))
                    Spacer(Modifier.height(15.dp))
                    Text(citation.type + " : " + citation.source, color = TexteSecondaire, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(citation.auteur, color = Or, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(18.dp))
            OutlinedButton(onClick = { afficherBibliotheque = !afficherBibliotheque }, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, Or), shape = RoundedCornerShape(14.dp)) {
                Text(if (afficherBibliotheque) "Masquer la bibliothèque" else "Explorer la bibliothèque")
            }
            if (afficherBibliotheque) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = rechercheBibliotheque, onValueChange = { rechercheBibliotheque = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Rechercher une réflexion, un thème ou un auteur") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("${resultatsBibliotheque.size} réflexion(s)", color = TexteSecondaire, fontSize = 12.sp)
                resultatsBibliotheque.forEach { element ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF17243A)), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.padding(15.dp)) {
                            Text(element.texte, color = Creme, fontSize = 14.sp, lineHeight = 21.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(element.source, color = Or, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(element.auteur, color = TexteSecondaire, fontSize = 11.sp)
                            Text(element.type, color = TexteSecondaire, fontSize = 10.sp)
                        }
                    }
                }
                if (resultatsBibliotheque.isEmpty()) Text("Aucun résultat. Essaie un autre mot.", color = TexteSecondaire, fontSize = 13.sp)
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "Une pensée chaque jour. De la discipline dans tes actions. De la patience dans tes projets.",
                color = TexteSecondaire,
                fontSize = 12.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (ouvrirParametres) {
        AlertDialog(
            onDismissRequest = { ouvrirParametres = false },
            title = { Text("Paramètres") },
            text = {
                Column {
                    Text("Notification quotidienne", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (notificationsActives) "Rappel quotidien : %02d h %02d".format(heureNotification, minuteNotification)
                        else "Le rappel quotidien est désactivé.",
                        color = TexteSecondaire
                    )
                    TextButton(onClick = choisirHeureNotification, modifier = Modifier.fillMaxWidth()) {
                        Text("Choisir l’heure du rappel")
                    }
                    TextButton(
                        onClick = verifierMiseAJour,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                    ) {
                        Text("Vérifier les mises à jour")
                    }
                    Text(
                        etatMiseAJour,
                        color = TexteSecondaire,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recevoir la citation du jour", modifier = Modifier.weight(1f))
                        Switch(
                            checked = notificationsActives,
                            onCheckedChange = { active ->
                                if (active) activerNotifications() else desactiverNotifications()
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { ouvrirParametres = false }) { Text("Fermer") }
            }
        )
    }
}
