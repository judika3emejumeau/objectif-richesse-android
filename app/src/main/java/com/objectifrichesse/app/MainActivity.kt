package com.objectifrichesse.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lightbulb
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
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val ComponentActivity.dataStore by preferencesDataStore(name = "objectif_richesse")
private val OBJECTIF_KEY = stringPreferencesKey("objectif_personnel")

private val Nuit = Color(0xFF101A2B)
private val NuitClaire = Color(0xFF1B2A41)
private val Or = Color(0xFFE6B85C)
private val Creme = Color(0xFFF4F0E7)
private val TexteSecondaire = Color(0xFFB7C1CF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val objectif by dataStore.data
                .map { preferences -> preferences[OBJECTIF_KEY] ?: "" }
                .collectAsState(initial = "")
            val scope = rememberCoroutineScope()

            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Nuit,
                    surface = NuitClaire,
                    primary = Or,
                    onPrimary = Nuit,
                    onBackground = Creme,
                    onSurface = Creme
                )
            ) {
                EcranAccueil(
                    objectif = objectif,
                    enregistrerObjectif = { valeur ->
                        scope.launch {
                            dataStore.edit { preferences ->
                                preferences[OBJECTIF_KEY] = valeur
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun EcranAccueil(
    objectif: String,
    enregistrerObjectif: (String) -> Unit
) {
    var afficherEdition by remember { mutableStateOf(false) }
    var saisie by remember(objectif) { mutableStateOf(objectif) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Nuit, Color(0xFF172943), Nuit)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Or.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Savings, contentDescription = null, tint = Or)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("OBJECTIF", color = TexteSecondaire, fontSize = 11.sp, letterSpacing = 2.sp)
                    Text("RICHESSE", color = Creme, fontWeight = FontWeight.Bold, fontSize = 17.sp, letterSpacing = 2.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("V 1.0", color = TexteSecondaire, fontSize = 11.sp)
            }

            Spacer(Modifier.height(48.dp))
            Text(
                "TON AVENIR COMMENCE MAINTENANT",
                color = Or,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.5.sp
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Je veux\ndevenir riche.",
                color = Creme,
                fontSize = 43.sp,
                lineHeight = 49.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "La richesse se construit avec une vision claire, des décisions réfléchies et des actions régulières.",
                color = TexteSecondaire,
                fontSize = 15.sp,
                lineHeight = 24.sp
            )

            Spacer(Modifier.height(30.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF20334D)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Flag, contentDescription = null, tint = Or)
                        Spacer(Modifier.width(9.dp))
                        Text("MON PREMIER OBJECTIF", color = Or, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (objectif.isBlank()) "Quel est ton premier objectif ?" else objectif,
                        color = Creme,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (objectif.isBlank()) "Définis une cible concrète. Tu pourras la modifier à tout moment."
                        else "Un objectif écrit devient plus facile à suivre.",
                        color = TexteSecondaire,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = {
                            saisie = objectif
                            afficherEdition = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Or, contentColor = Nuit),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (objectif.isBlank()) "Définir mon objectif" else "Modifier mon objectif", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Default.ArrowForward, contentDescription = null)
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF17243A)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = Or, modifier = Modifier.size(23.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("LE RAPPEL DU JOUR", color = Or, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Ne cherche pas seulement à gagner plus. Apprends à créer de la valeur, à gérer ton argent et à investir avec prudence.",
                            color = Creme,
                            fontSize = 14.sp,
                            lineHeight = 22.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
            Text(
                "Cette application est un outil de motivation et d'organisation. Elle ne promet aucun enrichissement rapide.",
                color = TexteSecondaire,
                fontSize = 11.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(20.dp))
        }
    }

    if (afficherEdition) {
        AlertDialog(
            onDismissRequest = { afficherEdition = false },
            title = { Text("Mon premier objectif") },
            text = {
                Column {
                    Text("Écris un objectif précis (ex. : épargner 100 000 FCFA).", fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = saisie,
                        onValueChange = { saisie = it },
                        singleLine = false,
                        minLines = 2,
                        label = { Text("Mon objectif") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        enregistrerObjectif(saisie.trim())
                        afficherEdition = false
                    }
                ) { Text("Enregistrer") }
            },
            dismissButton = {
                TextButton(onClick = { afficherEdition = false }) { Text("Annuler") }
            }
        )
    }
}
