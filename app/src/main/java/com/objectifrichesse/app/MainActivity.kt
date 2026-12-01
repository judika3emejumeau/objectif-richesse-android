package com.objectifrichesse.app

import android.Manifest
import android.app.DownloadManager
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.media.Ringtone
import android.media.RingtoneManager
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
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Calendar
import java.util.concurrent.TimeUnit

internal val Context.dataStore by preferencesDataStore(name = "objectif_richesse")
internal val NOTIFICATIONS_KEY = booleanPreferencesKey("notifications_actives")
internal val HEURE_NOTIFICATION_KEY = intPreferencesKey("heure_notification")
internal val MINUTE_NOTIFICATION_KEY = intPreferencesKey("minute_notification")
private val CONSENTEMENT_LEGAL_KEY = booleanPreferencesKey("consentement_legal")
private val FAVORIS_KEY = stringSetPreferencesKey("reflexions_favorites")
private val JOURNAL_KEY = stringPreferencesKey("journal_personnel")
private val JOURNAL_ENTRIES_KEY = stringSetPreferencesKey("journal_entrees")
private val JOURS_LUS_KEY = stringSetPreferencesKey("jours_reflexion_lus")
private val THEME_KEY = stringPreferencesKey("theme_application")
internal val SON_RAPPEL_KEY = stringPreferencesKey("son_rappel_uri")

private val Ivoire = Color(0xFFF5F2E9)
private val BlancChaud = Color(0xFFFFFEFA)
private val Encre = Color(0xFF252B25)
private val Vert = Color(0xFF526B55)
private val VertClair = Color(0xFFA8B99B)
private val Terre = Color(0xFFB58B4C)
private val Gris = Color(0xFF777D74)
private val Nuit = Color(0xFF171D19)
private val SurfaceNuit = Color(0xFF242C26)
private val TexteNuit = Color(0xFFECEDE5)

private fun couleursApplication(sombre: Boolean) = if (sombre) darkColorScheme(
    primary = VertClair,
    onPrimary = Nuit,
    secondary = Terre,
    background = Nuit,
    onBackground = TexteNuit,
    surface = SurfaceNuit,
    onSurface = TexteNuit,
    surfaceVariant = Color(0xFF303A32),
    onSurfaceVariant = Color(0xFFC2C9BE)
) else lightColorScheme(
    primary = Vert,
    onPrimary = Color.White,
    secondary = Terre,
    background = Ivoire,
    onBackground = Encre,
    surface = BlancChaud,
    onSurface = Encre,
    surfaceVariant = Color(0xFFEAE7DC),
    onSurfaceVariant = Gris
)

class MainActivity : ComponentActivity() {
    private var identifiantTelechargement = -1L
    private var uriApkTelecharge: Uri? = null
    private var apercuSon: Ringtone? = null
    private var etatApercuSon: androidx.compose.runtime.MutableState<Boolean>? = null
    private var attenteAutorisationAlarme = false
    private var heartbeatJob: Job? = null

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

    private val choixFichierSon = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        arreterApercuSon()
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
            lifecycleScope.launch {
                dataStore.edit { it[SON_RAPPEL_KEY] = uri.toString() }
                val prefs = dataStore.data.first()
                if (prefs[NOTIFICATIONS_KEY] == true) {
                    programmerNotifications(prefs[HEURE_NOTIFICATION_KEY] ?: 8, prefs[MINUTE_NOTIFICATION_KEY] ?: 0, uri.toString())
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(
            this, receptionTelechargement, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
        setContent {
            val preferences by dataStore.data.collectAsState(initial = androidx.datastore.preferences.core.emptyPreferences())
            var annoncesDistantes by remember { mutableStateOf(emptyList<AnnonceDistante>()) }
            LaunchedEffect(Unit) {
                annoncesDistantes = runCatching { GestionContenuDistant.chargerAnnonces() }.getOrDefault(emptyList())
            }
            val apercuSonEnCours = remember { mutableStateOf(false) }
            etatApercuSon = apercuSonEnCours
            var etatMiseAJour by remember { mutableStateOf("Aucune vérification effectuée.") }
            val notificationsActives = preferences[NOTIFICATIONS_KEY] ?: false
            val consentementAccepte = preferences[CONSENTEMENT_LEGAL_KEY] ?: false
            val analyticsEnabled = preferences[ANALYTICS_ENABLED_KEY] ?: false
            val heureNotification = preferences[HEURE_NOTIFICATION_KEY] ?: 8
            val minuteNotification = preferences[MINUTE_NOTIFICATION_KEY] ?: 0
            val favoris = preferences[FAVORIS_KEY] ?: emptySet()
            val anciennesNotes = preferences[JOURNAL_KEY] ?: ""
            val journalEntrees = preferences[JOURNAL_ENTRIES_KEY] ?: emptySet()
            LaunchedEffect(anciennesNotes, journalEntrees) {
                if (journalEntrees.isEmpty() && anciennesNotes.isNotBlank()) {
                    dataStore.edit { it[JOURNAL_ENTRIES_KEY] = setOf(System.currentTimeMillis().toString() + "|" + anciennesNotes) }
                }
            }
            val joursLus = preferences[JOURS_LUS_KEY] ?: emptySet()
            val themeChoisi = preferences[THEME_KEY] ?: "systeme"
            val sonRappelUri = preferences[SON_RAPPEL_KEY]
            val sombre = when (themeChoisi) {
                "clair" -> false
                "sombre" -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }

            MaterialTheme(colorScheme = couleursApplication(sombre)) {
                if (!consentementAccepte) {
                    EcranConsentement {
                        lifecycleScope.launch { dataStore.edit { it[CONSENTEMENT_LEGAL_KEY] = true } }
                    }
                } else {
                    ApplicationPrincipale(
                        annonces = annoncesDistantes,
                        notificationsActives = notificationsActives,
                        heureNotification = heureNotification,
                        minuteNotification = minuteNotification,
                        favoris = favoris,
                        journalEntrees = journalEntrees,
                        analyticsEnabled = analyticsEnabled,
                        choisirAnalytique = { active ->
                            lifecycleScope.launch { AnalyticsManager.definirActivation(this@MainActivity, active) }
                        },
                        enregistrerEvenement = { feature ->
                            lifecycleScope.launch { AnalyticsManager.enregistrer(this@MainActivity, "feature_used", featureKey = feature) }
                        },
                        enregistrerConsultation = { contentId ->
                            lifecycleScope.launch { AnalyticsManager.enregistrer(this@MainActivity, "content_view", contentId = contentId) }
                        },
                        joursLus = joursLus,
                        themeChoisi = themeChoisi,
                        sonRappelUri = sonRappelUri,
                        etatMiseAJour = etatMiseAJour,
                        enregistrerFavori = { texte ->
                            lifecycleScope.launch {
                                dataStore.edit { preferences ->
                                    val actuels = preferences[FAVORIS_KEY] ?: emptySet()
                                    preferences[FAVORIS_KEY] = if (texte in actuels) actuels - texte else actuels + texte
                                }
                                AnalyticsManager.enregistrer(this@MainActivity, "feature_used", featureKey = "favoris")
                            }
                        },
                        enregistrerJournal = { texte ->
                            lifecycleScope.launch {
                                dataStore.edit { prefs ->
                                    val anciennes = prefs[JOURNAL_ENTRIES_KEY] ?: emptySet()
                                    prefs[JOURNAL_ENTRIES_KEY] = anciennes + (System.currentTimeMillis().toString() + "|" + texte.trim())
                                    prefs.remove(JOURNAL_KEY)
                                }
                                AnalyticsManager.enregistrer(this@MainActivity, "feature_used", featureKey = "journal")
                            }
                        },
                        supprimerEntreeJournal = { entree ->
                            lifecycleScope.launch { dataStore.edit { prefs ->
                                val anciennes = prefs[JOURNAL_ENTRIES_KEY] ?: emptySet()
                                prefs[JOURNAL_ENTRIES_KEY] = anciennes - entree
                            } }
                        },
                        marquerLecture = {
                            val maintenant = Calendar.getInstance()
                            val date = "%04d-%02d-%02d".format(
                                maintenant.get(Calendar.YEAR), maintenant.get(Calendar.MONTH) + 1,
                                maintenant.get(Calendar.DAY_OF_MONTH)
                            )
                            lifecycleScope.launch {
                                dataStore.edit {
                                    val lus = it[JOURS_LUS_KEY] ?: emptySet()
                                    it[JOURS_LUS_KEY] = lus + date
                                }
                                AnalyticsManager.enregistrer(this@MainActivity, "feature_used", featureKey = "lecture_du_jour")
                            }
                        },
                        choisirTheme = { choix ->
                            lifecycleScope.launch { dataStore.edit { it[THEME_KEY] = choix } }
                        },
                        activerNotifications = { demanderAutorisationNotifications() },
                        desactiverNotifications = { supprimerNotifications() },
                        choisirHeureNotification = { afficherChoixHeure(heureNotification, minuteNotification) },
                        choisirSonRappel = {
                            arreterApercuSon()
                            apercuSonEnCours.value = false
                            choixFichierSon.launch(arrayOf("audio/*"))
                        },
                        testerSonRappel = {
                            if (apercuSonEnCours.value) {
                                arreterApercuSon()
                                apercuSonEnCours.value = false
                            } else {
                                apercuSonEnCours.value = jouerSonRappel(sonRappelUri)
                            }
                        },
                        apercuSonEnCours = apercuSonEnCours.value,
                        verifierMiseAJour = {
                            lifecycleScope.launch {
                                etatMiseAJour = "Recherche d'une nouvelle version…"
                                try {
                                    val disponible = GestionMisesAJour.verifier(this@MainActivity)
                                    if (disponible == null) etatMiseAJour = "Tu utilises déjà la dernière version."
                                    else {
                                        etatMiseAJour = "Version ${disponible.versionName} disponible. Téléchargement en cours…"
                                        identifiantTelechargement = GestionMisesAJour.telecharger(this@MainActivity, disponible)
                                    }
                                } catch (erreur: Exception) {
                                    etatMiseAJour = "Vérification impossible. Réessaie avec une connexion Internet."
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { AnalyticsManager.enregistrer(this@MainActivity, "app_open") }
        heartbeatJob?.cancel()
        heartbeatJob = lifecycleScope.launch {
            while (isActive) {
                delay(5 * 60 * 1000L)
                AnalyticsManager.enregistrer(this@MainActivity, "session_heartbeat")
            }
        }
    }

    override fun onStop() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        lifecycleScope.launch { AnalyticsManager.enregistrer(this@MainActivity, "app_close") }
        arreterApercuSon()
        etatApercuSon?.value = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && packageManager.canRequestPackageInstalls() && uriApkTelecharge != null) ouvrirInstallationApk()
        if (attenteAutorisationAlarme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) {
            attenteAutorisationAlarme = false
            enregistrerActivationNotifications()
        }
    }

    override fun onDestroy() {
        arreterApercuSon()
        etatApercuSon = null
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
        startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }

    private fun demanderAutorisationNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) demandeNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        else enregistrerActivationNotifications()
    }

    private fun enregistrerActivationNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) {
            attenteAutorisationAlarme = true
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            return
        }
        lifecycleScope.launch {
            dataStore.edit {
                it[NOTIFICATIONS_KEY] = true
                if (it[HEURE_NOTIFICATION_KEY] == null) it[HEURE_NOTIFICATION_KEY] = 8
                if (it[MINUTE_NOTIFICATION_KEY] == null) it[MINUTE_NOTIFICATION_KEY] = 0
            }
            val prefs = dataStore.data.first()
            programmerNotifications(prefs[HEURE_NOTIFICATION_KEY] ?: 8, prefs[MINUTE_NOTIFICATION_KEY] ?: 0, prefs[SON_RAPPEL_KEY])
        }
    }

    private fun supprimerNotifications() {
        lifecycleScope.launch {
            dataStore.edit { it[NOTIFICATIONS_KEY] = false }
            WorkManager.getInstance(this@MainActivity).cancelUniqueWork("citation_quotidienne")
            PlanificateurRappels.annuler(this@MainActivity)
        }
    }

    private fun afficherChoixHeure(heureActuelle: Int, minuteActuelle: Int) {
        TimePickerDialog(this, { _, heure, minute ->
            lifecycleScope.launch {
                dataStore.edit {
                    it[HEURE_NOTIFICATION_KEY] = heure
                    it[MINUTE_NOTIFICATION_KEY] = minute
                }
                val prefs = dataStore.data.first()
                if (prefs[NOTIFICATIONS_KEY] == true) programmerNotifications(heure, minute, prefs[SON_RAPPEL_KEY])
            }
        }, heureActuelle, minuteActuelle, true).show()
    }

    private fun programmerNotifications(heure: Int, minute: Int, sonUri: String? = null) {
        PlanificateurRappels.programmer(this, heure, minute, sonUri)
        WorkManager.getInstance(this).cancelUniqueWork("citation_quotidienne")
    }

    private fun jouerSonRappel(sonUri: String?): Boolean {
        arreterApercuSon()
        val uri = sonUri?.let(Uri::parse)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return false
        return try {
            val nouveauSon = RingtoneManager.getRingtone(this, uri) ?: return false
            apercuSon = nouveauSon
            nouveauSon.play()
            true
        } catch (_: Exception) {
            apercuSon = null
            false
        }
    }

    private fun arreterApercuSon() {
        try {
            apercuSon?.stop()
        } catch (_: Exception) {
            // La lecture peut déjà être terminée ou interrompue par Android.
        } finally {
            apercuSon = null
        }
    }
}

@Composable
private fun EcranConsentement(accepter: () -> Unit) {
    var basDuTexteLu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(Nuit).verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text("ASCENSION", color = Terre, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Spacer(Modifier.height(24.dp))
        Text("Conditions d’utilisation et confidentialité", color = TexteNuit, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 31.sp)
        Spacer(Modifier.height(18.dp))
        Text("Avant d’utiliser l’application, prends connaissance des informations suivantes.", color = Color(0xFFB9C2B8), fontSize = 14.sp)
        Spacer(Modifier.height(20.dp))
        TexteLegal("1. Nature du contenu", "ASCENSION propose des réflexions éducatives sur l’organisation financière, l’apprentissage et la discipline. Ces contenus ne constituent ni un conseil financier personnalisé, ni une promesse de gain, ni une recommandation d’investissement.")
        TexteLegal("2. Utilisation de l’application", "Tu restes responsable de tes décisions financières. Vérifie les informations importantes auprès de sources fiables et ne prends pas de risque que tu ne comprends pas.")
        TexteLegal("3. Données et confidentialité", "ASCENSION ne demande aucun compte. Tes préférences, favoris, journal et historique restent sur ton téléphone. Les statistiques anonymes sont désactivées par défaut et peuvent être activées ou désactivées dans Paramètres. Si tu les actives, un identifiant aléatoire d’installation et des événements d’utilisation (ouverture, fonctionnalités et contenus consultés, version de l’application) peuvent être transmis lorsque la connexion revient. Aucun nom, e-mail, texte du journal, texte des favoris ou contenu personnel n’est envoyé. L’application reste utilisable hors ligne.")
        TexteLegal("4. Mises à jour et disponibilité", "L’installation d’une mise à jour téléchargée nécessite ta confirmation dans Android. Une connexion Internet est nécessaire pour vérifier et télécharger les versions.")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = basDuTexteLu, onCheckedChange = { basDuTexteLu = it })
            Text("J’ai lu et j’accepte ces conditions.", color = TexteNuit, fontSize = 13.sp)
        }
        Button(
            onClick = accepter, enabled = basDuTexteLu, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Terre, contentColor = Nuit)
        ) { Text("Continuer", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun TexteLegal(titre: String, contenu: String) {
    Spacer(Modifier.height(16.dp))
    Text(titre, color = Terre, fontWeight = FontWeight.SemiBold)
    Text(contenu, color = TexteNuit, fontSize = 14.sp, lineHeight = 21.sp)
}

@Composable
private fun ApplicationPrincipale(
    annonces: List<AnnonceDistante>,
    notificationsActives: Boolean,
    heureNotification: Int,
    minuteNotification: Int,
    favoris: Set<String>,
    journalEntrees: Set<String>,
    analyticsEnabled: Boolean,
    choisirAnalytique: (Boolean) -> Unit,
    enregistrerEvenement: (String) -> Unit,
    enregistrerConsultation: (String) -> Unit,
    joursLus: Set<String>,
    themeChoisi: String,
    sonRappelUri: String?,
    etatMiseAJour: String,
    enregistrerFavori: (String) -> Unit,
    enregistrerJournal: (String) -> Unit,
    supprimerEntreeJournal: (String) -> Unit,
    marquerLecture: () -> Unit,
    choisirTheme: (String) -> Unit,
    activerNotifications: () -> Unit,
    desactiverNotifications: () -> Unit,
    choisirHeureNotification: () -> Unit,
    choisirSonRappel: () -> Unit,
    testerSonRappel: () -> Unit,
    apercuSonEnCours: Boolean,
    verifierMiseAJour: () -> Unit
) {
    var onglet by remember { mutableIntStateOf(0) }
    val calendrier = Calendar.getInstance()
    val index = (calendrier.get(Calendar.DAY_OF_YEAR) + calendrier.get(Calendar.YEAR) * 366) % BibliothequeReflexions.toutes.size
    val reflexionDuJour = BibliothequeReflexions.toutes[index]
    val identifiantReflexion = "reflexion_" + index.toString().padStart(3, '0')
    val context = LocalContext.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                val elements = listOf(
                    Triple("Accueil", Icons.Default.Home, 0),
                    Triple("Explorer", Icons.Default.Search, 1),
                    Triple("Favoris", Icons.Default.Favorite, 2),
                    Triple("Journal", Icons.Default.Edit, 3),
                    Triple("Profil", Icons.Default.Person, 4)
                )
                elements.forEach { (titre, icone, numero) ->
                    NavigationBarItem(
                        selected = onglet == numero,
                        onClick = {
                            if (onglet != numero) {
                                onglet = numero
                                enregistrerEvenement(listOf("accueil", "explorer", "favoris", "journal", "profil")[numero])
                            }
                        },
                        icon = { Icon(icone, contentDescription = titre) },
                        label = { Text(titre, fontSize = 10.sp) }
                    )
                }
            }
        }
    ) { marge ->
        Box(Modifier.fillMaxSize().padding(marge)) {
            when (onglet) {
                0 -> Accueil(
                    annonces = annonces,
                    reflexion = reflexionDuJour,
                    contentId = identifiantReflexion,
                    enregistrerConsultation = enregistrerConsultation,
                    favoris = favoris,
                    joursLus = joursLus,
                    enregistrerFavori = enregistrerFavori,
                    marquerLecture = marquerLecture,
                    ouvrirExplorer = { onglet = 1 },
                    partager = {
                        val texte = "${reflexionDuJour.texte}\n\n${reflexionDuJour.source} — ${reflexionDuJour.auteur}\n\nASCENSION"
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, texte)
                        }, "Partager la réflexion"))
                    }
                )
                1 -> Explorer(favoris, enregistrerFavori)
                2 -> ListeReflexions(
                    titre = "Mes favoris",
                    sousTitre = "Les réflexions que tu souhaites retrouver.",
                    reflexions = BibliothequeReflexions.toutes.filter { it.texte in favoris },
                    favoris = favoris,
                    enregistrerFavori = enregistrerFavori
                )
                3 -> Journal(journalEntrees, enregistrerJournal, supprimerEntreeJournal)
                else -> Profil(
                    themeChoisi, choisirTheme, analyticsEnabled, choisirAnalytique, notificationsActives, heureNotification, minuteNotification,
                    sonRappelUri, choisirSonRappel, testerSonRappel, apercuSonEnCours,
                    activerNotifications, desactiverNotifications, choisirHeureNotification,
                    verifierMiseAJour, etatMiseAJour
                )
            }
        }
    }
}

@Composable
private fun ConteneurPage(contenu: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface.copy(alpha = 0.38f))))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        content = contenu
    )
}

@Composable
private fun EntetePage(surtitre: String, titre: String, description: String? = null) {
    Text(surtitre.uppercase(), color = MaterialTheme.colorScheme.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
    Spacer(Modifier.height(7.dp))
    Text(titre, color = MaterialTheme.colorScheme.onBackground, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    if (description != null) {
        Spacer(Modifier.height(6.dp))
        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun Accueil(
    annonces: List<AnnonceDistante>,
    reflexion: Reflexion,
    contentId: String,
    enregistrerConsultation: (String) -> Unit,
    favoris: Set<String>,
    joursLus: Set<String>,
    enregistrerFavori: (String) -> Unit,
    marquerLecture: () -> Unit,
    ouvrirExplorer: () -> Unit,
    partager: () -> Unit
) {
    val estFavori = reflexion.texte in favoris
    LaunchedEffect(contentId) { enregistrerConsultation(contentId) }
    ConteneurPage {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(11.dp))
            Text("ASCENSION", color = MaterialTheme.colorScheme.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        }
        Spacer(Modifier.height(34.dp))
        Text("Construis ton avenir,\nun jour après l’autre.", color = MaterialTheme.colorScheme.onBackground, fontSize = 29.sp, lineHeight = 35.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(9.dp))
        Text("Des idées utiles. Des habitudes solides. Des décisions réfléchies.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 21.sp)
        if (annonces.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("INFORMATIONS ET ANNONCES", color = MaterialTheme.colorScheme.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(9.dp))
            annonces.take(3).forEach { annonce ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f))
                ) {
                    Column(Modifier.padding(15.dp)) {
                        Text(annonce.titre, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Spacer(Modifier.height(5.dp))
                        Text(annonce.message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(26.dp))
        Card(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            Column(Modifier.padding(21.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("LA RÉFLEXION DU JOUR", color = MaterialTheme.colorScheme.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(19.dp))
                Text(reflexion.texte, color = MaterialTheme.colorScheme.onSurface, fontSize = 19.sp, lineHeight = 29.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                Spacer(Modifier.height(12.dp))
                Text(reflexion.source, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Text(reflexion.auteur, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(15.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { enregistrerFavori(reflexion.texte) }) {
                        Icon(if (estFavori) Icons.Default.Favorite else Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (estFavori) "Enregistré" else "Favori")
                    }
                    TextButton(onClick = partager) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Partager")
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = marquerLecture, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Lu")
                    }
                }
            }
        }
        OutlinedButton(onClick = ouvrirExplorer, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Explorer toute la bibliothèque")
        }
        Spacer(Modifier.height(20.dp))
        Text("Une pensée chaque jour. De la discipline dans tes actions. De la patience dans tes projets.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Explorer(favoris: Set<String>, enregistrerFavori: (String) -> Unit) {
    var recherche by remember { mutableStateOf("") }
    var categorie by remember { mutableStateOf("Tout") }
    val categories = listOf("Tout", "Argent", "Discipline", "Objectifs", "Entrepreneuriat", "Investissement", "Prudence")
    val resultats = BibliothequeReflexions.toutes.filter { reflexion ->
        val correspondRecherche = recherche.isBlank() ||
            reflexion.texte.contains(recherche, true) || reflexion.source.contains(recherche, true) || reflexion.auteur.contains(recherche, true)
        val correspondCategorie = when (categorie) {
            "Tout" -> true
            "Argent" -> reflexion.source.contains("financ", true) || reflexion.source.contains("budget", true) || reflexion.source.contains("épargne", true)
            "Discipline" -> reflexion.source.contains("discipline", true) || reflexion.source.contains("rigueur", true)
            "Objectifs" -> reflexion.source.contains("objectif", true) || reflexion.source.contains("progression", true)
            "Entrepreneuriat" -> reflexion.source.contains("entrepreneuriat", true) || reflexion.source.contains("commerce", true) || reflexion.source.contains("gestion", true)
            "Investissement" -> reflexion.source.contains("investissement", true)
            else -> reflexion.source.contains("prudence", true) || reflexion.source.contains("sécurité", true) || reflexion.source.contains("arnaques", true)
        }
        correspondRecherche && correspondCategorie
    }
    ConteneurPage {
        EntetePage("La bibliothèque", "Explorer", "Retrouve une idée selon tes besoins du moment.")
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = recherche, onValueChange = { recherche = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Rechercher une réflexion…") }, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true, shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            categories.forEach { nom ->
                FilterChip(selected = categorie == nom, onClick = { categorie = nom }, label = { Text(nom) })
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("${resultats.size} réflexion(s)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        Spacer(Modifier.height(7.dp))
        if (resultats.isEmpty()) TexteVide("Aucun résultat. Essaie un autre mot ou une autre catégorie.")
        else resultats.forEach { CarteReflexion(it, it.texte in favoris, enregistrerFavori) }
    }
}

@Composable
private fun ListeReflexions(
    titre: String,
    sousTitre: String,
    reflexions: List<Reflexion>,
    favoris: Set<String>,
    enregistrerFavori: (String) -> Unit
) {
    ConteneurPage {
        EntetePage("Ta sélection", titre, sousTitre)
        Spacer(Modifier.height(18.dp))
        if (reflexions.isEmpty()) TexteVide("Tu n’as pas encore ajouté de favori. Enregistre une réflexion pour la retrouver ici.")
        else reflexions.forEach { CarteReflexion(it, it.texte in favoris, enregistrerFavori) }
    }
}

@Composable
private fun CarteReflexion(reflexion: Reflexion, estFavori: Boolean, enregistrerFavori: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(reflexion.texte, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, lineHeight = 23.sp)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(reflexion.source, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(reflexion.auteur, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                }
                IconButton(onClick = { enregistrerFavori(reflexion.texte) }) {
                    Icon(if (estFavori) Icons.Default.Favorite else Icons.Default.Bookmark, contentDescription = "Ajouter ou retirer des favoris", tint = if (estFavori) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Journal(entreesBrutes: Set<String>, enregistrerJournal: (String) -> Unit, supprimerEntree: (String) -> Unit) {
    var texte by remember { mutableStateOf("") }
    var confirme by remember { mutableStateOf(false) }
    val entrees = entreesBrutes.mapNotNull { ligne ->
        val pos = ligne.indexOf("|")
        if (pos <= 0) null else ligne.substring(0,pos).toLongOrNull()?.let { it to ligne.substring(pos+1) }
    }.sortedByDescending { it.first }
    ConteneurPage {
        EntetePage("Prendre du recul", "Mon journal", "Chaque enregistrement devient une note datée. Tes anciennes notes sont conservées sur cet appareil.")
        Spacer(Modifier.height(18.dp))
        Card(shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp)) {
                Text("NOUVELLE NOTE", color = MaterialTheme.colorScheme.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = texte, onValueChange = { texte = it; confirme = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 170.dp), placeholder = { Text("Qu’ai-je décidé ? Quelle action vais-je entreprendre ?") }, minLines = 6, shape = RoundedCornerShape(12.dp))
                Spacer(Modifier.height(12.dp))
                Button(onClick = { if (texte.isNotBlank()) { enregistrerJournal(texte.trim()); texte = ""; confirme = true } }, enabled = texte.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Enregistrer cette note") }
                if (confirme) { Spacer(Modifier.height(8.dp)); Text("Nouvelle note enregistrée.", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp) }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("MES ENTRÉES (" + entrees.size + ")", color = MaterialTheme.colorScheme.secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(10.dp))
        if (entrees.isEmpty()) Text("Ton journal est encore vide. Ta première note apparaîtra ici.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        else entrees.forEach { (instant, contenu) ->
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(java.text.SimpleDateFormat("dd/MM/yyyy à HH:mm", java.util.Locale.getDefault()).format(java.util.Date(instant)), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.secondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { supprimerEntree(instant.toString() + "|" + contenu) }) { Text("Supprimer") }
                    }
                    Text(contenu, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}
@Composable
private fun Profil(
    themeChoisi: String,
    choisirTheme: (String) -> Unit,
    analyticsEnabled: Boolean,
    choisirAnalytique: (Boolean) -> Unit,
    notificationsActives: Boolean,
    heureNotification: Int,
    minuteNotification: Int,
    sonRappelUri: String?,
    choisirSonRappel: () -> Unit,
    testerSonRappel: () -> Unit,
    apercuSonEnCours: Boolean,
    activerNotifications: () -> Unit,
    desactiverNotifications: () -> Unit,
    choisirHeureNotification: () -> Unit,
    verifierMiseAJour: () -> Unit,
    etatMiseAJour: String
) {
    ConteneurPage {
        EntetePage("Préférences", "Paramètres", "Personnalise l’application et retrouve tes réglages.")
        Spacer(Modifier.height(18.dp))
        CarteParametres("Apparence") {
            Text("Thème de l’application", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("systeme" to "Système", "clair" to "Clair", "sombre" to "Sombre").forEach { (valeur, libelle) ->
                    FilterChip(selected = themeChoisi == valeur, onClick = { choisirTheme(valeur) }, label = { Text(libelle) })
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        CarteParametres("Statistiques anonymes") {
            Text("Aide à comprendre l’utilisation d’ASCENSION. Aucun compte n’est créé et aucune note personnelle n’est transmise.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (analyticsEnabled) "Collecte anonyme activée" else "Collecte anonyme désactivée", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    Text("Tu peux modifier ce choix à tout moment.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                Switch(checked = analyticsEnabled, onCheckedChange = choisirAnalytique)
            }
        }
        Spacer(Modifier.height(12.dp))
        CarteParametres("Rappel quotidien") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Réflexion du jour", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    Text(if (notificationsActives) "Rappel à %02d h %02d".format(heureNotification, minuteNotification) else "Rappel désactivé", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Switch(checked = notificationsActives, onCheckedChange = { if (it) activerNotifications() else desactiverNotifications() })
            }
            TextButton(onClick = choisirHeureNotification, enabled = notificationsActives) {
                Text("Modifier l’heure")
            }
        }
        Spacer(Modifier.height(12.dp))
        CarteParametres("Son du rappel") {
            Text(if (sonRappelUri == null) "Son système par défaut" else "Fichier audio personnel sélectionné", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = choisirSonRappel, modifier = Modifier.weight(1f)) { Text("Choisir un son") }
                TextButton(onClick = testerSonRappel) {
                    Icon(
                        if (apercuSonEnCours) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (apercuSonEnCours) "Arrêter l'écoute" else "Écouter le son"
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (apercuSonEnCours) "Arrêter" else "Écouter")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        CarteParametres("Mises à jour") {
            Text("Version actuelle : 1.6.0", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
            Button(onClick = verifierMiseAJour, modifier = Modifier.fillMaxWidth()) { Text("Vérifier les mises à jour") }
            Text(etatMiseAJour, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(12.dp))
        CarteParametres("À propos") {
            Text("ASCENSION", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Text("Une application de réflexion, de discipline et de progression personnelle. Les contenus sont éducatifs et ne constituent pas des conseils financiers personnalisés.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun CarteParametres(titre: String, contenu: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(titre, color = MaterialTheme.colorScheme.secondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(12.dp))
            contenu()
        }
    }
}

@Composable
private fun TexteVide(message: String) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Text(message, modifier = Modifier.padding(18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
    }
}
