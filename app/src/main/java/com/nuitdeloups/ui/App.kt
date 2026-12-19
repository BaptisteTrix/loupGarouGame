package com.nuitdeloups.ui

import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuitdeloups.Store
import com.nuitdeloups.engine.*
import java.util.Locale

private enum class Screen { HOME, PLAYERS, ROLES, DEAL, GAME, RULES }

private val nightColors = darkColorScheme(
    primary = Color(0xFFF3E5AB), onPrimary = Color(0xFF10132B),
    background = Color(0xFF10132B), surface = Color(0xFF1B1F40), surfaceVariant = Color(0xFF262B55),
)
private val dayColors = darkColorScheme(
    primary = Color(0xFFFFC66B), onPrimary = Color(0xFF2A1B10),
    background = Color(0xFF3A2A22), surface = Color(0xFF4A362B), surfaceVariant = Color(0xFF5A4334),
)

@Composable
fun App(store: Store) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    val names = remember { mutableStateListOf<String>().apply { addAll(store.loadNames()) } }
    val roles = remember { mutableStateMapOf<Role, Int>() }
    var captain by remember { mutableStateOf(true) }
    var setup by remember { mutableStateOf<Setup?>(null) }
    var game by remember { mutableStateOf<Game?>(null) }
    val answers = remember { mutableStateListOf<List<Int>>() }
    var version by remember { mutableIntStateOf(0) }

    fun resume() {
        val saved = store.loadGame() ?: return
        val restored = Game(saved.first)
        saved.second.forEach { restored.submit(it) }
        answers.clear(); answers.addAll(saved.second)
        setup = saved.first; game = restored; screen = Screen.GAME
    }

    // Après recréation de l'activité, les objets en mémoire sont perdus : on reprend la sauvegarde.
    LaunchedEffect(Unit) {
        if (screen == Screen.GAME && game == null) resume()
        if ((screen == Screen.GAME && game == null) || screen == Screen.DEAL || screen == Screen.ROLES) screen = Screen.HOME
    }

    val night = screen != Screen.GAME || run { version; game?.prompt?.night ?: true }
    MaterialTheme(colorScheme = if (night) nightColors else dayColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.safeDrawingPadding().padding(16.dp)) {
                BackHandler(screen != Screen.HOME) {
                    screen = when (screen) {
                        Screen.ROLES -> Screen.PLAYERS
                        else -> Screen.HOME
                    }
                }
                when (screen) {
                    Screen.HOME -> Home(
                        canResume = store.hasGame(),
                        onNew = { screen = Screen.PLAYERS },
                        onResume = ::resume,
                        onRules = { screen = Screen.RULES },
                    )
                    Screen.RULES -> Rules { screen = Screen.HOME }
                    Screen.PLAYERS -> Players(names) {
                        store.saveNames(names)
                        roles.clear(); roles.putAll(Setups.suggest(names.size))
                        screen = Screen.ROLES
                    }
                    Screen.ROLES -> Roles(names, roles, captain, { captain = it }) {
                        // Ordre fixe des rôles pour que la même graine redonne la même distribution.
                        val ordered = Role.entries.filter { (roles[it] ?: 0) > 0 }.associateWith { roles.getValue(it) }
                        setup = Setup(names.toList(), ordered, captain, System.nanoTime())
                        screen = Screen.DEAL
                    }
                    Screen.DEAL -> setup?.let { s ->
                        Distribution(s) {
                            answers.clear()
                            game = Game(s)
                            store.saveGame(s, answers)
                            screen = Screen.GAME
                        }
                    }
                    Screen.GAME -> game?.let { g ->
                        GameScreen(
                            game = g,
                            version = version,
                            canUndo = answers.isNotEmpty(),
                            onAnswer = { a ->
                                g.submit(a)
                                answers.add(a)
                                store.saveGame(g.setup, answers)
                                version++
                            },
                            onUndo = {
                                answers.removeAt(answers.lastIndex)
                                game = Game(g.setup).also { fresh -> answers.forEach { fresh.submit(it) } }
                                store.saveGame(g.setup, answers)
                                version++
                            },
                            onQuit = { screen = Screen.HOME },
                            onFinish = { store.clearGame(); game = null; screen = Screen.HOME },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(
    text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled) { Text(text, fontSize = 17.sp) }

@Composable
private fun Home(canResume: Boolean, onNew: () -> Unit, onResume: () -> Unit, onRules: () -> Unit) {
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("🌕🐺", fontSize = 72.sp)
        Title("Nuit de Loups")
        Text("Le maître du jeu dans votre poche", textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        BigButton("Nouvelle partie", onClick = onNew)
        if (canResume) BigButton("Reprendre la partie", onClick = onResume)
        OutlinedButton(onRules, Modifier.fillMaxWidth()) { Text("Rôles et règles") }
    }
}

@Composable
private fun Rules(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Title("Rôles et règles")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(
                    "Un joueur tient le téléphone et mène la partie. La nuit, il appelle les rôles dans l'ordre affiché ; " +
                        "le jour, le village débat puis vote. Le village gagne quand tous les loups sont morts, " +
                        "les loups quand il ne reste qu'eux.",
                )
            }
            Camp.entries.forEach { camp ->
                item { Text(camp.label, style = MaterialTheme.typography.titleLarge) }
                items(Role.entries.filter { it.camp == camp }) { role ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${role.icon} ${role.label}", fontWeight = FontWeight.Bold)
                            Text(role.description)
                        }
                    }
                }
            }
        }
        BigButton("Retour", onClick = onBack)
    }
}

@Composable
private fun Players(names: MutableList<String>, onNext: () -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    fun add() {
        val name = input.trim()
        if (name.isNotEmpty() && names.none { it.equals(name, ignoreCase = true) }) {
            names.add(name)
            input = ""
        }
    }
    Column(Modifier.fillMaxSize().imePadding(), Arrangement.spacedBy(8.dp)) {
        Title("Joueurs (${names.size})")
        Text("Ajoutez-les dans l'ordre autour de la table, en tournant vers la gauche.")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                input, { input = it.take(20) }, Modifier.weight(1f), label = { Text("Prénom") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
            )
            Button(::add) { Text("Ajouter") }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(names.toList()) { name ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${names.indexOf(name) + 1}. $name", Modifier.weight(1f), fontSize = 18.sp)
                    TextButton({ names.remove(name) }) { Text("Retirer") }
                }
            }
        }
        val missing = Setups.MIN_PLAYERS - names.size
        BigButton(if (missing > 0) "Encore $missing joueur(s)" else "Choisir les rôles", missing <= 0, onNext)
    }
}

@Composable
private fun Roles(
    names: List<String>,
    roles: MutableMap<Role, Int>,
    captain: Boolean,
    onCaptain: (Boolean) -> Unit,
    onDeal: () -> Unit,
) {
    val total = roles.values.sum()
    val needed = Setups.cardsNeeded(names.size, roles)
    val error = Setups.validate(names, roles)
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
        Title("Cartes : $total / $needed")
        Row {
            TextButton({ roles.clear(); roles.putAll(Setups.suggest(names.size)) }) { Text("Composition conseillée") }
            TextButton({ roles.clear() }) { Text("Tout retirer") }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🎖️ Élire un Capitaine", Modifier.weight(1f))
                    Switch(captain, onCaptain)
                }
            }
            items(Role.entries.toList()) { role ->
                val count = roles[role] ?: 0
                var details by remember { mutableStateOf(false) }
                Card(Modifier.fillMaxWidth().clickable { details = !details }) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${role.icon} ${role.label}", Modifier.weight(1f), fontWeight = if (count > 0) FontWeight.Bold else null)
                            TextButton({ if (count - role.step <= 0) roles.remove(role) else roles[role] = count - role.step }, enabled = count > 0) {
                                Text("−", fontSize = 22.sp)
                            }
                            Text("$count")
                            TextButton({ roles[role] = count + role.step }, enabled = count + role.step <= role.max) {
                                Text("+", fontSize = 22.sp)
                            }
                        }
                        if (details) Text(role.description, Modifier.padding(bottom = 8.dp))
                    }
                }
            }
        }
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
        BigButton("Distribuer les cartes", error == null, onDeal)
    }
}

@Composable
private fun Distribution(setup: Setup, onDone: () -> Unit) {
    val deal = remember(setup) { Setups.deal(setup) }
    var index by remember(setup) { mutableIntStateOf(0) }
    var shown by remember(setup) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        if (index >= setup.names.size) {
            Title("Cartes distribuées")
            Text("Rendez le téléphone au maître du jeu.", textAlign = TextAlign.Center)
            BigButton("Commencer la partie", onClick = onDone)
        } else {
            val name = setup.names[index]
            Title(name)
            if (!shown) {
                Text("Prenez le téléphone, à l'abri des regards.", textAlign = TextAlign.Center)
                BigButton("Voir ma carte") { shown = true }
            } else {
                val role = deal.players[index]
                Text(role.icon, fontSize = 80.sp)
                Title(role.label)
                Text("Camp : ${role.camp.label}")
                Text(role.description, textAlign = TextAlign.Center)
                BigButton("Cacher et passer au suivant") { shown = false; index++ }
            }
        }
    }
}

@Composable
private fun rememberSpeaker(): (String) -> Unit {
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    val tts = remember { TextToSpeech(context) { ready = it == TextToSpeech.SUCCESS } }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    return { text ->
        if (ready) {
            tts.language = Locale.FRENCH
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "narration")
        }
    }
}

/** Phrases à lire à voix haute : elles ne nomment jamais un joueur. Null : rien à annoncer. */
private fun narration(title: String): String? = when {
    title.startsWith("Nuit") -> "Le village s'endort. Fermez tous les yeux."
    title == "Le jour se lève" -> "Le jour se lève. Le village se réveille."
    title == "Cupidon" -> "Cupidon se réveille et désigne deux amoureux."
    title == "Voyante" -> "La Voyante se réveille et désigne un joueur."
    title == "Les Loups-Garous" -> "Les Loups-Garous se réveillent et choisissent leur victime."
    title.startsWith("Sorcière") -> "La Sorcière se réveille."
    title == "Salvateur" -> "Le Salvateur se réveille et protège quelqu'un."
    title == "Débat" -> "Le village débat."
    title.startsWith("Vote") -> "C'est l'heure du vote."
    title == "Pyromane" -> "Le Pyromane se réveille."
    title == "Les Deux Sœurs" -> "Les deux sœurs, réveillez-vous."
    title == "Les Trois Frères" -> "Les trois frères, réveillez-vous."
    title in setOf(
        "Voleur", "Comédien", "Enfant Sauvage", "Chien-Loup", "Grand Méchant Loup", "Loup-Garou Blanc",
        "Infect Père des Loups", "Gitane", "Renard", "Corbeau", "Joueur de Flûte", "Abominable Sectaire",
    ) -> "$title, réveillez-vous."
    else -> null
}

@Composable
private fun GameScreen(
    game: Game,
    version: Int,
    canUndo: Boolean,
    onAnswer: (List<Int>) -> Unit,
    onUndo: () -> Unit,
    onQuit: () -> Unit,
    onFinish: () -> Unit,
) {
    val prompt = remember(game, version) { game.prompt }
    val selected = remember(game, version) { mutableStateListOf<Int>() }
    var showBoard by remember { mutableStateOf(false) }
    val speak = rememberSpeaker()
    val announce = if (prompt.kind == Kind.END) null else narration(prompt.title)

    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (prompt.night) "🌙 Nuit ${game.night}" else "☀️ Jour ${game.night}", Modifier.weight(1f))
            TextButton({ showBoard = true }) { Text("Joueurs") }
            TextButton(onUndo, enabled = canUndo) { Text("Annuler") }
            TextButton(onQuit) { Text("Menu") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            Title(prompt.title)
            Text(prompt.text, fontSize = 19.sp)
            if (announce != null) TextButton({ speak(announce) }) { Text("🔊 Lire l'annonce") }
            if (prompt.kind == Kind.SELECT) {
                prompt.candidates.forEach { id ->
                    val player = game.players[id]
                    FilterChip(
                        selected = id in selected,
                        onClick = {
                            if (id in selected) selected.remove(id)
                            else {
                                if (prompt.max == 1) selected.clear()
                                if (selected.size < prompt.max) selected.add(id)
                            }
                        },
                        label = { Text(player.name, fontSize = 18.sp, modifier = Modifier.padding(vertical = 10.dp)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        when (prompt.kind) {
            Kind.INFO -> BigButton("Continuer") { onAnswer(emptyList()) }
            Kind.CHOICE -> prompt.options.forEachIndexed { i, option -> BigButton(option) { onAnswer(listOf(i)) } }
            Kind.SELECT -> BigButton(
                when {
                    selected.isEmpty() && prompt.min == 0 -> "Personne"
                    selected.size < prompt.min -> "Choisissez ${prompt.min} joueur(s)"
                    else -> "Valider"
                },
                selected.size >= prompt.min,
            ) { onAnswer(selected.toList()) }
            Kind.END -> BigButton("Terminer", onClick = onFinish)
        }
    }

    if (showBoard) {
        AlertDialog(
            onDismissRequest = { showBoard = false },
            confirmButton = { TextButton({ showBoard = false }) { Text("Fermer") } },
            title = { Text("Réservé au maître du jeu") },
            text = {
                LazyColumn {
                    items(game.players) { p ->
                        val marks = buildString {
                            if (game.captain == p) append(" 🎖️")
                            if (p.lover) append(" 💘")
                            if (p.charmed) append(" 🎵")
                            if (p.doused) append(" ⛽")
                            if (p.turned) append(" 🐺")
                        }
                        Text(
                            "${if (p.alive) "" else "💀 "}${p.name} — ${p.role.icon} ${p.role.label}$marks",
                            Modifier.padding(vertical = 4.dp),
                            color = if (p.alive) Color.Unspecified else Color.Gray,
                        )
                    }
                }
            },
        )
    }
}
