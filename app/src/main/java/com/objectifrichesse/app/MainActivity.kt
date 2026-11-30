package com.objectifrichesse.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Savings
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
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

private val ComponentActivity.dataStore by preferencesDataStore(name = "objectif_richesse")
private val TITRE_KEY = stringPreferencesKey("titre_personnel")
private val OBJECTIF_KEY = stringPreferencesKey("objectif_personnel")
private val Nuit = Color(0xFF101A2B)
private val NuitClaire = Color(0xFF1B2A41)
private val Or = Color(0xFFE6B85C)
private val Creme = Color(0xFFF4F0E7)
private val TexteSecondaire = Color(0xFFB7C1CF)

class MainActivity : ComponentActivity() {
    private val demandeNotification = registerForActivityResult(ActivityResultContracts.RequestPermission()) { autorise ->
        if (autorise) programmerNotifications()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val titre by dataStore.data.map { it[TITRE_KEY] ?: "Mon cap, ma progression" }.collectAsState(initial = "Mon cap, ma progression")
            val objectif by dataStore.data.map { it[OBJECTIF_KEY] ?: "" }.collectAsState(initial = "")
            val scope = rememberCoroutineScope()
            MaterialTheme(colorScheme = darkColorScheme(
                background = Nuit, surface = NuitClaire, primary = Or,
                onPrimary = Nuit, onBackground = Creme, onSurface = Creme
            )) {
                EcranAccueil(
                    titre = titre,
                    objectif = objectif,
                    enregistrerTitre = { valeur -> scope.launch { dataStore.edit { it[TITRE_KEY] = valeur } } },
                    enregistrerObjectif = { valeur -> scope.launch { dataStore.edit { it[OBJECTIF_KEY] = valeur } } },
                    activerNotifications = { demanderAutorisationNotifications() },
                    desactiverNotifications = { WorkManager.getInstance(this).cancelUniqueWork("citation_quotidienne") }
                )
            }
        }
    }

    private fun demanderAutorisationNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            demandeNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            programmerNotifications()
        }
    }

    private fun programmerNotifications() {
        val maintenant = Calendar.getInstance()
        val prochain = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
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
private fun EcranAccueil(
    titre: String,
    objectif: String,
    enregistrerTitre: (String) -> Unit,
    enregistrerObjectif: (String) -> Unit,
    activerNotifications: () -> Unit,
    desactiverNotifications: () -> Unit
) {
    var modifierTitre by remember { mutableStateOf(false) }
    var modifierObjectif by remember { mutableStateOf(false) }
    var saisieTitre by remember(titre) { mutableStateOf(titre) }
    var saisieObjectif by remember(objectif) { mutableStateOf(objectif) }
    var notificationsActives by remember { mutableStateOf(false) }
    var indexCitation by remember {
        mutableIntStateOf(Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % BibliothequeReflexions.toutes.size)
    }
    val citation = BibliothequeReflexions.toutes[indexCitation]

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Nuit, Color(0xFF172943), Nuit)))) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).background(Or.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Savings, contentDescription = null, tint = Or)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("OBJECTIF", color = TexteSecondaire, fontSize = 11.sp, letterSpacing = 2.sp)
                    Text("RICHESSE", color = Creme, fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = 2.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("V 1.1", color = TexteSecondaire, fontSize = 11.sp)
            }

            Spacer(Modifier.height(38.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(titre, color = Or, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { saisieTitre = titre; modifierTitre = true }) {
                    Icon(Icons.Default.Edit, contentDescription = "Modifier le titre", tint = Or)
                }
            }
            Text("Avancer avec méthode, discipline et lucidité.", color = Creme, fontSize = 30.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(26.dp))

            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF20334D)), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("MON OBJECTIF", color = Or, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(if (objectif.isBlank()) "Quel objectif veux-tu atteindre ?" else objectif, color = Creme, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { saisieObjectif = objectif; modifierObjectif = true }, colors = ButtonDefaults.buttonColors(containerColor = Or, contentColor = Nuit), modifier = Modifier.fillMaxWidth()) {
                        Text(if (objectif.isBlank()) "Définir mon objectif" else "Modifier mon objectif")
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17243A)), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Or)
                        Spacer(Modifier.width(9.dp))
                        Text("LA RÉFLEXION DU JOUR", color = Or, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("« " + citation.texte + " »", color = Creme, fontSize = 16.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(14.dp))
                    Text(citation.type + " : " + citation.source, color = TexteSecondaire, fontSize = 12.sp)
                    Text(citation.auteur, color = Or, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { indexCitation = (indexCitation + 1) % BibliothequeReflexions.toutes.size }) {
                        Text("Voir une autre réflexion", color = Or)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF20334D)), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = Or)
                        Spacer(Modifier.width(8.dp))
                        Text("RAPPEL QUOTIDIEN · 08 H 00", color = Or, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Reçois une réflexion chaque matin. La notification peut être légèrement retardée par Android selon les réglages de batterie.", color = TexteSecondaire, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { notificationsActives = true; activerNotifications() }, colors = ButtonDefaults.buttonColors(containerColor = Or, contentColor = Nuit), modifier = Modifier.weight(1f)) {
                            Text("Activer")
                        }
                        OutlinedButton(onClick = { notificationsActives = false; desactiverNotifications(); }, modifier = Modifier.weight(1f)) {
                            Text("Désactiver", color = Creme)
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("Les réflexions inspirées de livres sont reformulées : elles ne sont pas présentées comme des citations mot à mot.", color = TexteSecondaire, fontSize = 11.sp, lineHeight = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }

    if (modifierTitre) {
        AlertDialog(
            onDismissRequest = { modifierTitre = false },
            title = { Text("Personnaliser le titre") },
            text = { OutlinedTextField(value = saisieTitre, onValueChange = { saisieTitre = it }, label = { Text("Titre de l'accueil") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { enregistrerTitre(saisieTitre.trim().ifBlank { "Mon cap, ma progression" }); modifierTitre = false }) { Text("Enregistrer") } },
            dismissButton = { TextButton(onClick = { modifierTitre = false }) { Text("Annuler") } }
        )
    }
    if (modifierObjectif) {
        AlertDialog(
            onDismissRequest = { modifierObjectif = false },
            title = { Text("Mon objectif") },
            text = { OutlinedTextField(value = saisieObjectif, onValueChange = { saisieObjectif = it }, label = { Text("Décris ton objectif") }, minLines = 2) },
            confirmButton = { TextButton(onClick = { enregistrerObjectif(saisieObjectif.trim()); modifierObjectif = false }) { Text("Enregistrer") } },
            dismissButton = { TextButton(onClick = { modifierObjectif = false }) { Text("Annuler") } }
        )
    }
}
