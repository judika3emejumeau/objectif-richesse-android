package bf.ascension.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private const val BASE_URL = "https://uhvfiixnrlgngfzuiejq.supabase.co"
private const val PUBLIC_KEY = "sb_publishable_rr_plYslhxlO1KIy4XnimQ_L_Sy47nq"
private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
private val http = OkHttpClient()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AscensionAdminApp() }
    }
}

private suspend fun connexion(email: String, password: String): String = withContext(Dispatchers.IO) {
    val body = JSONObject().put("email", email).put("password", password).toString()
    val request = Request.Builder()
        .url("$BASE_URL/auth/v1/token?grant_type=password")
        .addHeader("apikey", PUBLIC_KEY)
        .post(body.toRequestBody(JSON_TYPE))
        .build()
    http.newCall(request).execute().use { response ->
        val text = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            val message = runCatching {
                val json = JSONObject(text)
                json.optString("msg").ifBlank { json.optString("message") }
            }.getOrNull()
            throw IOException(message?.ifBlank { "Connexion refusée (HTTP ${response.code})." } ?: "Connexion refusée (HTTP ${response.code}).")
        }
        JSONObject(text).optString("access_token").takeIf(String::isNotBlank)
            ?: throw IOException("Jeton de session absent.")
    }
}

private suspend fun charger(token: String, action: String): String = withContext(Dispatchers.IO) {
    val body = JSONObject().put("action", action).toString()
    val request = Request.Builder()
        .url("$BASE_URL/functions/v1/ascension-admin")
        .addHeader("apikey", PUBLIC_KEY)
        .addHeader("Authorization", "Bearer $token")
        .post(body.toRequestBody(JSON_TYPE))
        .build()
    http.newCall(request).execute().use { response ->
        val text = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            val message = runCatching {
                val json = JSONObject(text)
                json.optString("error").ifBlank { json.optString("message") }
            }.getOrNull()
            throw IOException(message?.ifBlank { "Erreur serveur (HTTP ${response.code})." } ?: "Erreur serveur (HTTP ${response.code}).")
        }
        text
    }
}

private data class Section(val titre: String, val action: String, val icone: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun AscensionAdminApp() {
    val sections = listOf(
        Section("Vue générale", "overview", Icons.Default.Dashboard),
        Section("Contenus", "content_list", Icons.Default.Article),
        Section("Fonctionnalités", "flags_list", Icons.Default.ToggleOn),
        Section("Annonces", "announcements_list", Icons.Default.Campaign),
        Section("Versions", "releases_list", Icons.Default.SystemUpdate)
    )
    var jeton by remember { mutableStateOf<String?>(null) }
    var email by remember { mutableStateOf("") }
    var motDePasse by remember { mutableStateOf("") }
    var selection by remember { mutableIntStateOf(0) }
    var donnees by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf("") }
    var chargement by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF9CC7FF), secondary = Color(0xFF83D6C5),
        background = Color(0xFF0B1018), surface = Color(0xFF151D29),
        onBackground = Color(0xFFEAF0F8), onSurface = Color(0xFFEAF0F8)
    )) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF0B1018)) {
            if (jeton == null) {
                EcranConnexion(
                    email, motDePasse, chargement, erreur,
                    { email = it }, { motDePasse = it },
                    {
                        scope.launch {
                            chargement = true
                            erreur = ""
                            try {
                                val session = connexion(email.trim(), motDePasse)
                                jeton = session
                                selection = 0
                                donnees = charger(session, "overview")
                            } catch (e: Exception) {
                                erreur = e.message ?: "Connexion impossible."
                            } finally { chargement = false }
                        }
                    }
                )
            } else {
                EcranAdministration(
                    sections, selection, donnees, chargement, erreur,
                    onSelection = { index ->
                        selection = index
                        scope.launch {
                            chargement = true
                            erreur = ""
                            try { donnees = charger(jeton!!, sections[index].action) }
                            catch (e: Exception) { erreur = e.message ?: "Chargement impossible." }
                            finally { chargement = false }
                        }
                    },
                    actualiser = {
                        scope.launch {
                            chargement = true
                            erreur = ""
                            try { donnees = charger(jeton!!, sections[selection].action) }
                            catch (e: Exception) { erreur = e.message ?: "Chargement impossible." }
                            finally { chargement = false }
                        }
                    },
                    deconnexion = { jeton = null; donnees = ""; motDePasse = "" }
                )
            }
        }
    }
}

@Composable
private fun EcranConnexion(
    email: String, motDePasse: String, chargement: Boolean, erreur: String,
    changerEmail: (String) -> Unit, changerMotDePasse: (String) -> Unit, connecter: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().padding(26.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(76.dp).background(Color(0xFF1C3445), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.AdminPanelSettings, null, tint = Color(0xFF9CC7FF), modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text("ASCENSION", fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text("ADMINISTRATION MOBILE", color = Color(0xFF9AA9BC), fontSize = 11.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(34.dp))
        OutlinedTextField(
            value = email, onValueChange = changerEmail, modifier = Modifier.fillMaxWidth(),
            label = { Text("Adresse e-mail administrateur") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = motDePasse, onValueChange = changerMotDePasse, modifier = Modifier.fillMaxWidth(),
            label = { Text("Mot de passe") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation()
        )
        if (erreur.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(erreur, color = Color(0xFFFF8D8D), fontSize = 13.sp)
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = connecter, enabled = !chargement && email.isNotBlank() && motDePasse.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (chargement) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text("Se connecter")
        }
        Spacer(Modifier.height(18.dp))
        Text("Accès réservé aux administrateurs autorisés.", color = Color(0xFF8795A8), fontSize = 12.sp)
    }
}

@Composable
private fun EcranAdministration(
    sections: List<Section>, selection: Int, donnees: String, chargement: Boolean, erreur: String,
    onSelection: (Int) -> Unit, actualiser: () -> Unit, deconnexion: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF111A26)).padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("ASCENSION", fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Text("Console d'administration", color = Color(0xFF9AA9BC), fontSize = 12.sp)
            }
            IconButton(onClick = actualiser) { Icon(Icons.Default.Refresh, "Actualiser") }
            IconButton(onClick = deconnexion) { Icon(Icons.Default.Logout, "Déconnexion") }
        }
        ScrollableTabRow(selectedTabIndex = selection, containerColor = Color(0xFF111A26), edgePadding = 8.dp) {
            sections.forEachIndexed { index, section ->
                Tab(
                    selected = selection == index, onClick = { if (selection != index) onSelection(index) },
                    text = { Text(section.titre, fontSize = 12.sp) },
                    icon = { Icon(section.icone, null, modifier = Modifier.size(18.dp)) }
                )
            }
        }
        if (chargement) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (erreur.isNotBlank()) Text(erreur, Modifier.padding(16.dp), color = Color(0xFFFF8D8D))
        if (selection == 0) ContenuVueGenerale(donnees) else ContenuListe(donnees, sections[selection].titre)
    }
}

@Composable
private fun ContenuVueGenerale(brut: String) {
    val json = remember(brut) { runCatching { JSONObject(brut) }.getOrNull() }
    val source = json?.optJSONObject("data") ?: json
    val indicateurs = listOf(
        "total_installations" to "Installations totales",
        "active_24h" to "Actives · 24 h",
        "active_7d" to "Actives · 7 jours",
        "active_30d" to "Actives · 30 jours",
        "events_24h" to "Événements · 24 h",
        "sessions_24h" to "Sessions · 24 h"
    ).mapNotNull { (cle, titre) ->
        if (source?.has(cle) == true) titre to source.opt(cle).toString() else null
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Vue générale", fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("Indicateurs synchronisés avec le serveur.", color = Color(0xFF9AA9BC), fontSize = 12.sp)
        }
        if (indicateurs.isEmpty()) {
            item { CarteDonnees("Réponse du serveur", brut.ifBlank { "Aucune donnée reçue." }) }
        } else {
            items(indicateurs.chunked(2).size) { index ->
                val paire = indicateurs.chunked(2)[index]
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    paire.forEach { (titre, valeur) -> CarteStatistique(titre, valeur, Modifier.weight(1f)) }
                    if (paire.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item { CarteDonnees("Données détaillées", json?.toString(2) ?: brut) }
        }
    }
}

@Composable
private fun ContenuListe(brut: String, titre: String) {
    val lisible = remember(brut) {
        runCatching {
            when {
                brut.trim().startsWith("{") -> JSONObject(brut).toString(2)
                brut.trim().startsWith("[") -> JSONArray(brut).toString(2)
                else -> brut
            }
        }.getOrDefault(brut)
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(titre, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("Données chargées depuis le serveur d'administration.", color = Color(0xFF9AA9BC), fontSize = 12.sp)
        }
        item { CarteDonnees("Réponse", lisible.ifBlank { "Aucune donnée retournée." }) }
    }
}

@Composable
private fun CarteStatistique(titre: String, valeur: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF172333)), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(titre, color = Color(0xFF9AA9BC), fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Text(valeur, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9CC7FF))
        }
    }
}

@Composable
private fun CarteDonnees(titre: String, contenu: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF172333)), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(titre, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(contenu, color = Color(0xFFD0DAE7), fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}
