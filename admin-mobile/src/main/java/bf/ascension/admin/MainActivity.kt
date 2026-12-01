package bf.ascension.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import java.util.UUID

private const val BASE_URL = "https://uhvfiixnrlgngfzuiejq.supabase.co"
private const val PUBLIC_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InVodmZpaXhucmxnbmdmenVpZWpxIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTYxMjY3ODYsImV4cCI6MjExMTcwMjc4Nn0.OLKD81AuKyLKDqYRAO2TO1r1P8NZ4_yq0ifqQxpsDVk"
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
    val request = Request.Builder().url("$BASE_URL/auth/v1/token?grant_type=password")
        .addHeader("apikey", PUBLIC_KEY).post(body.toRequestBody(JSON_TYPE)).build()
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

private suspend fun adminAppel(token: String, payload: JSONObject): JSONObject = withContext(Dispatchers.IO) {
    val request = Request.Builder().url("$BASE_URL/functions/v1/ascension-admin")
        .addHeader("apikey", PUBLIC_KEY).addHeader("Authorization", "Bearer $token")
        .post(payload.toString().toRequestBody(JSON_TYPE)).build()
    http.newCall(request).execute().use { response ->
        val text = response.body?.string().orEmpty()
        val json = runCatching { JSONObject(text) }.getOrElse { JSONObject().put("error", text) }
        if (!response.isSuccessful) {
            val message = json.optString("error").ifBlank { "Erreur serveur (HTTP ${response.code})." }
            val detail = json.optString("detail")
            throw IOException(if (detail.isNotBlank()) "$message : $detail" else message)
        }
        json
    }
}

private data class Section(val titre: String, val action: String, val icone: androidx.compose.ui.graphics.vector.ImageVector)
private data class Champ(val cle: String, val libelle: String, val type: String = "texte")

private val sections = listOf(
    Section("Vue générale", "overview", Icons.Default.Dashboard),
    Section("Contenus", "content_list", Icons.Default.Article),
    Section("Fonctionnalités", "flags_list", Icons.Default.ToggleOn),
    Section("Annonces", "announcements_list", Icons.Default.Campaign),
    Section("Versions", "releases_list", Icons.Default.SystemUpdate)
)

private fun champsPour(index: Int): List<Champ> = when (index) {
    1 -> listOf(Champ("title", "Titre"), Champ("body", "Contenu", "long"), Champ("category", "Catégorie"), Champ("is_published", "Publié", "bool"), Champ("sort_order", "Ordre", "nombre"))
    2 -> listOf(Champ("feature_key", "Clé de fonctionnalité"), Champ("description", "Description"), Champ("enabled", "Activée", "bool"))
    3 -> listOf(Champ("title", "Titre"), Champ("message", "Message", "long"), Champ("is_published", "Publié", "bool"), Champ("starts_at", "Début (ISO 8601, facultatif)"), Champ("ends_at", "Fin (ISO 8601, facultatif)"))
    else -> listOf(Champ("version_name", "Nom de version"), Champ("version_code", "Code version", "nombre"), Champ("download_url", "URL de l'APK"), Champ("release_notes", "Notes de version", "long"), Champ("is_latest", "Version la plus récente", "bool"), Champ("is_mandatory", "Mise à jour obligatoire", "bool"))
}

private fun clePrimaire(index: Int) = when (index) {
    1, 3 -> "id"
    2 -> "feature_key"
    else -> "version_name"
}

@Composable
private fun AscensionAdminApp() {
    var jeton by remember { mutableStateOf<String?>(null) }
    var email by remember { mutableStateOf("") }
    var motDePasse by remember { mutableStateOf("") }
    var selection by remember { mutableIntStateOf(0) }
    var reponse by remember { mutableStateOf(JSONObject()) }
    var erreur by remember { mutableStateOf("") }
    var chargement by remember { mutableStateOf(false) }
    var editeurOuvert by remember { mutableStateOf(false) }
    var valeurs by remember { mutableStateOf(mapOf<String, String>()) }
    var identifiantEdition by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun charger(index: Int, token: String) {
        scope.launch {
            chargement = true
            erreur = ""
            try {
                reponse = adminAppel(token, JSONObject().put("action", sections[index].action))
            } catch (e: Exception) { erreur = e.message ?: "Chargement impossible." }
            finally { chargement = false }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF9CC7FF), secondary = Color(0xFF83D6C5),
        background = Color(0xFF0B1018), surface = Color(0xFF151D29),
        onBackground = Color(0xFFEAF0F8), onSurface = Color(0xFFEAF0F8)
    )) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF0B1018)) {
            if (jeton == null) {
                EcranConnexion(email, motDePasse, chargement, erreur,
                    { email = it }, { motDePasse = it },
                    {
                        scope.launch {
                            chargement = true; erreur = ""
                            try {
                                val session = connexion(email.trim(), motDePasse)
                                jeton = session
                                selection = 0
                                reponse = adminAppel(session, JSONObject().put("action", "overview"))
                            } catch (e: Exception) { erreur = e.message ?: "Connexion impossible." }
                            finally { chargement = false }
                        }
                    })
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().background(Color(0xFF111A26)).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("ASCENSION", fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                            Text("Administration mobile", color = Color(0xFF9AA9BC), fontSize = 12.sp)
                        }
                        IconButton(onClick = { charger(selection, jeton!!) }) { Icon(Icons.Default.Refresh, "Actualiser") }
                        IconButton(onClick = { jeton = null; motDePasse = ""; reponse = JSONObject() }) { Icon(Icons.Default.Logout, "Déconnexion") }
                    }
                    ScrollableTabRow(selectedTabIndex = selection, containerColor = Color(0xFF111A26), edgePadding = 6.dp) {
                        sections.forEachIndexed { index, section ->
                            Tab(selection == index, onClick = {
                                selection = index
                                charger(index, jeton!!)
                            }, text = { Text(section.titre, fontSize = 11.sp) }, icon = { Icon(section.icone, null, Modifier.size(17.dp)) })
                        }
                    }
                    if (chargement) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (erreur.isNotBlank()) Text(erreur, Modifier.padding(14.dp), color = Color(0xFFFF8D8D), fontSize = 13.sp)
                    if (selection == 0) VueGenerale(reponse)
                    else GestionRessource(selection, reponse, onAjouter = {
                        identifiantEdition = null
                        valeurs = champsPour(selection).associate { it.cle to if (it.type == "bool") "false" else "" }
                        if (selection == 1 || selection == 3) valeurs = valeurs + ("id" to UUID.randomUUID().toString())
                        editeurOuvert = true
                    }, onModifier = { record ->
                        identifiantEdition = record.optString(clePrimaire(selection)).ifBlank { null }
                        valeurs = champsPour(selection).associate { champ ->
                            champ.cle to when (val v = record.opt(champ.cle)) {
                                null, JSONObject.NULL -> ""
                                is Boolean -> v.toString()
                                else -> v.toString()
                            }
                        }
                        if (selection == 1 || selection == 3) valeurs = valeurs + ("id" to record.optString("id"))
                        editeurOuvert = true
                    }, onSupprimer = { record ->
                        scope.launch {
                            chargement = true; erreur = ""
                            try {
                                val key = record.optString(clePrimaire(selection))
                                adminAppel(jeton!!, JSONObject().put("action", actionRessource(selection, "delete")).put("id", key))
                                reponse = adminAppel(jeton!!, JSONObject().put("action", sections[selection].action))
                            } catch (e: Exception) { erreur = e.message ?: "Suppression impossible." }
                            finally { chargement = false }
                        }
                    })
                }
                if (editeurOuvert) EditeurDialog(selection, valeurs, identifiantEdition, onValeurs = { valeurs = it },
                    fermer = { editeurOuvert = false },
                    enregistrer = {
                        scope.launch {
                            chargement = true; erreur = ""
                            try {
                                val record = JSONObject()
                                champsPour(selection).forEach { champ ->
                                    val value = valeurs[champ.cle].orEmpty()
                                    when (champ.type) {
                                        "bool" -> record.put(champ.cle, value.equals("true", true))
                                        "nombre" -> if (value.isNotBlank()) record.put(champ.cle, value.toInt())
                                        else -> if (value.isNotBlank()) record.put(champ.cle, value)
                                    }
                                }
                                if (selection == 1 || selection == 3) record.put("id", valeurs["id"])
                                adminAppel(jeton!!, JSONObject().put("action", actionRessource(selection, "save")).put("record", record))
                                reponse = adminAppel(jeton!!, JSONObject().put("action", sections[selection].action))
                                editeurOuvert = false
                            } catch (e: Exception) { erreur = e.message ?: "Enregistrement impossible." }
                            finally { chargement = false }
                        }
                    })
            }
        }
    }
}

private fun actionRessource(index: Int, operation: String) = when (index) {
    1 -> "content_$operation"
    2 -> "flags_$operation"
    3 -> "announcements_$operation"
    else -> "releases_$operation"
}

@Composable
private fun EcranConnexion(email: String, motDePasse: String, chargement: Boolean, erreur: String,
    changerEmail: (String) -> Unit, changerMotDePasse: (String) -> Unit, connecter: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(26.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).background(Color(0xFF1C3445), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.AdminPanelSettings, null, tint = Color(0xFF9CC7FF), modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text("ASCENSION", fontSize = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text("ADMINISTRATION MOBILE", color = Color(0xFF9AA9BC), fontSize = 11.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(34.dp))
        OutlinedTextField(email, changerEmail, Modifier.fillMaxWidth(), label = { Text("E-mail administrateur") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(motDePasse, changerMotDePasse, Modifier.fillMaxWidth(), label = { Text("Mot de passe") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        if (erreur.isNotBlank()) { Spacer(Modifier.height(12.dp)); Text(erreur, color = Color(0xFFFF8D8D), fontSize = 13.sp) }
        Spacer(Modifier.height(20.dp))
        Button(connecter, enabled = !chargement && email.isNotBlank() && motDePasse.isNotBlank(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
            if (chargement) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Se connecter")
        }
        Spacer(Modifier.height(18.dp))
        Text("Accès réservé aux administrateurs autorisés.", color = Color(0xFF8795A8), fontSize = 12.sp)
    }
}

@Composable
private fun VueGenerale(reponse: JSONObject) {
    val data = reponse.optJSONObject("data") ?: reponse
    val cartes = listOf(
        "total_installations" to "Installations totales",
        "active_24h" to "Actives · 24 h",
        "active_7d" to "Actives · 7 jours",
        "active_30d" to "Actives · 30 jours",
        "events_24h" to "Événements · 24 h",
        "sessions_24h" to "Sessions · 24 h"
    ).filter { data.has(it.first) }
    val activite = data.optJSONArray("daily_activity") ?: JSONArray()
    val fonctionnalites = data.optJSONArray("top_features") ?: JSONArray()
    val contenus = data.optJSONArray("top_content") ?: JSONArray()
    var afficherJson by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Vue générale", fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("Indicateurs synchronisés avec le serveur.", color = Color(0xFF9AA9BC), fontSize = 12.sp)
        }
        if (cartes.isNotEmpty()) {
            items(cartes.chunked(2)) { paire ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    paire.forEach { (key, title) ->
                        CarteStat(title, data.opt(key).toString(), Modifier.weight(1f))
                    }
                    if (paire.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        if (activite.length() > 0) {
            item {
                CarteGraphique("Activité quotidienne", "Nombre d’événements reçus par jour") {
                    val debut = maxOf(0, activite.length() - 7)
                    val lignes = (debut until activite.length()).map { activite.getJSONObject(it) }
                    val maximum = maxOf(1, lignes.maxOf { it.optInt("events") })
                    lignes.forEach { ligne ->
                        val valeur = ligne.optInt("events")
                        val fraction = (valeur.toFloat() / maximum).coerceIn(0f, 1f)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(ligne.optString("day").takeLast(5), modifier = Modifier.width(48.dp), color = Color(0xFF9AA9BC), fontSize = 10.sp)
                            Box(Modifier.weight(1f).height(11.dp).background(Color(0xFF26374A), RoundedCornerShape(8.dp))) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Color(0xFF6FA8E8), RoundedCornerShape(8.dp)))
                            }
                            Text(valeur.toString(), modifier = Modifier.width(30.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        if (fonctionnalites.length() > 0) {
            item {
                CarteGraphique("Fonctionnalités les plus utilisées", "Utilisations enregistrées sur la période analysée") {
                    val lignes = (0 until fonctionnalites.length()).map { fonctionnalites.getJSONObject(it) }
                    val maximum = maxOf(1, lignes.maxOf { it.optInt("uses") })
                    lignes.forEach { ligne ->
                        val valeur = ligne.optInt("uses")
                        val fraction = (valeur.toFloat() / maximum).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ligne.optString("feature_key"), modifier = Modifier.weight(1f), fontSize = 12.sp)
                                Text(valeur.toString(), color = Color(0xFF9CC7FF), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                            Box(Modifier.fillMaxWidth().height(8.dp).background(Color(0xFF26374A), RoundedCornerShape(8.dp))) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Color(0xFF83D6C5), RoundedCornerShape(8.dp)))
                            }
                        }
                    }
                }
            }
        }

        if (contenus.length() > 0) {
            item {
                CarteGraphique("Contenus les plus consultés", "Consultations enregistrées") {
                    (0 until contenus.length()).forEach { index ->
                        val ligne = contenus.getJSONObject(index)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ligne.optString("content_id"), modifier = Modifier.weight(1f), fontSize = 12.sp)
                            Text("${ligne.optInt("views")} vues", color = Color(0xFF9CC7FF), fontSize = 12.sp)
                        }
                        if (index < contenus.length() - 1) HorizontalDivider(color = Color(0xFF26374A))
                    }
                }
            }
        }

        item {
            OutlinedButton(onClick = { afficherJson = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Code, null)
                Spacer(Modifier.width(8.dp))
                Text("Afficher les données techniques (JSON)")
            }
        }
    }

    if (afficherJson) {
        AlertDialog(
            onDismissRequest = { afficherJson = false },
            title = { Text("Données techniques") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    Text(data.toString(2), color = Color(0xFFD0DAE7), fontSize = 11.sp, lineHeight = 15.sp)
                }
            },
            confirmButton = { TextButton(onClick = { afficherJson = false }) { Text("Fermer") } }
        )
    }
}

@Composable
private fun CarteGraphique(titre: String, description: String, contenu: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF172333)), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text(titre, fontWeight = FontWeight.SemiBold)
            Text(description, color = Color(0xFF9AA9BC), fontSize = 11.sp)
            contenu()
        }
    }
}

@Composable
private fun GestionRessource(index: Int, reponse: JSONObject, onAjouter: () -> Unit,
    onModifier: (JSONObject) -> Unit, onSupprimer: (JSONObject) -> Unit) {
    val liste = reponse.optJSONArray("data") ?: JSONArray()
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(sections[index].titre, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("${liste.length()} élément(s)", color = Color(0xFF9AA9BC), fontSize = 12.sp)
                }
                Button(onClick = onAjouter) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("Ajouter") }
            }
        }
        if (liste.length() == 0) item { Carte("Aucun élément", "Appuie sur Ajouter pour créer le premier élément.") }
        items((0 until liste.length()).map { liste.getJSONObject(it) }) { record ->
            val title = when (index) {
                1, 3 -> record.optString("title").ifBlank { record.optString("id") }
                2 -> record.optString("feature_key")
                else -> record.optString("version_name")
            }
            val subtitle = when (index) {
                1 -> "${record.optString("category")} · ${if (record.optBoolean("is_published")) "Publié" else "Brouillon"}"
                2 -> record.optString("description").ifBlank { if (record.optBoolean("enabled")) "Activée" else "Désactivée" }
                3 -> if (record.optBoolean("is_published")) "Publiée" else "Non publiée"
                else -> "Code ${record.optString("version_code")} · ${if (record.optBoolean("is_latest")) "Dernière version" else "Archive"}"
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF172333)), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(title.ifBlank { "Sans titre" }, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, color = Color(0xFF9AA9BC), fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { onModifier(record) }) { Icon(Icons.Default.Edit, null); Text("Modifier") }
                        TextButton(onClick = { onSupprimer(record) }, colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFFF8D8D))) { Icon(Icons.Default.Delete, null); Text("Supprimer") }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditeurDialog(index: Int, valeurs: Map<String, String>, identifiantEdition: String?,
    onValeurs: (Map<String, String>) -> Unit, fermer: () -> Unit, enregistrer: () -> Unit) {
    AlertDialog(onDismissRequest = fermer,
        title = { Text(if (identifiantEdition == null) "Nouvel élément" else "Modifier l'élément") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(champsPour(index)) { champ ->
                        if (champ.type == "bool") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = valeurs[champ.cle].equals("true", true),
                                    onCheckedChange = { onValeurs(valeurs + (champ.cle to it.toString())) })
                                Text(champ.libelle)
                            }
                        } else {
                            OutlinedTextField(
                                value = valeurs[champ.cle].orEmpty(),
                                onValueChange = { onValeurs(valeurs + (champ.cle to it)) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(champ.libelle) },
                                minLines = if (champ.type == "long") 3 else 1,
                                keyboardOptions = if (champ.type == "nombre") KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = enregistrer) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = fermer) { Text("Annuler") } }
    )
}

@Composable
private fun CarteStat(titre: String, valeur: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF172333)), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(15.dp)) {
            Text(titre, color = Color(0xFF9AA9BC), fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Text(valeur, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9CC7FF))
        }
    }
}

@Composable
private fun Carte(titre: String, contenu: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF172333)), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Text(titre, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(contenu, color = Color(0xFFD0DAE7), fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}
