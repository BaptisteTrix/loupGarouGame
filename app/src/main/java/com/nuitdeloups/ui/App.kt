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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.foundation.ScrollState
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

    val day = screen == Screen.GAME && run { version; game?.prompt?.night == false }
    NightTheme(day) {
        Box(Modifier.fillMaxSize()) {
            Scenery(day, hero = screen == Screen.HOME, Modifier.fillMaxSize())
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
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
}

@Composable
private fun Home(canResume: Boolean, onNew: () -> Unit, onResume: () -> Unit, onRules: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = maxHeight * 0.47f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Title("Nuit de Loups", size = 42)
            Text("Le village s'endort…", fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontSize = 18.sp)
        }
        Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter), Arrangement.spacedBy(10.dp)) {
            BigButton("Nouvelle partie", onClick = onNew)
            if (canResume) BigButton("Reprendre la partie", secondary = true, onClick = onResume)
            BigButton("Rôles et règles", secondary = true, onClick = onRules)
            Box(Modifier.align(Alignment.CenterHorizontally)) { UpdateButton() }
        }
    }
}

@Composable
private fun Rules(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
        Title("Rôles et règles")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Panel(Modifier.fillMaxWidth()) {
                    Text(
                        "Un joueur tient le téléphone et mène la partie. La nuit, il appelle les rôles dans l'ordre affiché ; " +
                            "le jour, le village débat puis vote. Le village gagne quand tous les loups sont morts, " +
                            "les loups quand il ne reste qu'eux.",
                    )
                }
            }
            Camp.entries.forEach { camp ->
                item { Title(camp.label, Modifier.padding(top = 8.dp), size = 22) }
                items(Role.entries.filter { it.camp == camp }) { role ->
                    Panel(Modifier.fillMaxWidth(), edge = campColor(camp).copy(alpha = 0.7f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Medallion(role.icon, campColor(camp))
                            Column {
                                Text(role.label, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, fontSize = 17.sp)
                                Text(role.description)
                            }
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
    Column(Modifier.fillMaxSize().imePadding(), Arrangement.spacedBy(10.dp)) {
        Title("Les villageois (${names.size})")
        Text("Ajoutez-les dans l'ordre autour de la table, en tournant vers la gauche.")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                input, { input = it.take(20) }, Modifier.weight(1f), label = { Text("Prénom") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
            Button(::add) { Text("Ajouter") }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(names.toList()) { name ->
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Medallion("${names.indexOf(name) + 1}", campColor(Camp.VILLAGE), size = 34)
                        Text(name, Modifier.weight(1f), fontSize = 19.sp, fontFamily = FontFamily.Serif)
                        TextButton({ names.remove(name) }) { Text("Retirer") }
                    }
                }
            }
        }
        val missing = Setups.MIN_PLAYERS - names.size
        BigButton(if (missing > 0) "Encore $missing joueur(s)" else "Choisir les rôles", missing <= 0, onClick = onNext)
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
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🎖️ Élire un Capitaine", Modifier.weight(1f))
                        Switch(captain, onCaptain)
                    }
                }
            }
            items(Role.entries.toList()) { role ->
                val count = roles[role] ?: 0
                var details by remember { mutableStateOf(false) }
                val color = campColor(role.camp)
                Panel(
                    Modifier.fillMaxWidth().clickable { details = !details },
                    edge = if (count > 0) MaterialTheme.colorScheme.primary else color.copy(alpha = 0.45f),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Medallion(role.icon, color, size = 38)
                        Text(
                            role.label, Modifier.weight(1f).padding(horizontal = 10.dp),
                            fontFamily = FontFamily.Serif, fontWeight = if (count > 0) FontWeight.Bold else null,
                        )
                        TextButton({ if (count - role.step <= 0) roles.remove(role) else roles[role] = count - role.step }, enabled = count > 0) {
                            Text("−", fontSize = 22.sp)
                        }
                        Text("$count", fontWeight = FontWeight.Bold)
                        TextButton({ roles[role] = count + role.step }, enabled = count + role.step <= role.max) {
                            Text("+", fontSize = 22.sp)
                        }
                    }
                    if (details) Text(role.description, Modifier.padding(top = 8.dp))
                }
            }
        }
        if (error != null) Panel(Modifier.fillMaxWidth()) { Text(error, color = MaterialTheme.colorScheme.error) }
        BigButton("Distribuer les cartes", error == null, onClick = onDeal)
    }
}

@Composable
private fun Distribution(setup: Setup, onDone: () -> Unit) {
    val deal = remember(setup) { Setups.deal(setup) }
    var index by remember(setup) { mutableIntStateOf(0) }
    var shown by remember(setup) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        if (index >= setup.names.size) {
            Spacer(Modifier.weight(1f))
            Title("Cartes distribuées")
            Text("Rendez le téléphone au maître du jeu.", textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            BigButton("Commencer la partie", onClick = onDone)
        } else {
            Title(setup.names[index])
            Text(if (shown) "Retenez votre rôle en silence." else "Prenez le téléphone, à l'abri des regards.", textAlign = TextAlign.Center)
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                // Une carte neuve par joueur : aucune animation ne repart du rôle précédent.
                key(index) {
                    RoleCard(if (shown) deal.players[index] else null, Modifier.fillMaxHeight().widthIn(max = 300.dp).fillMaxWidth())
                }
            }
            if (!shown) BigButton("Voir ma carte") { shown = true }
            else BigButton("Cacher et passer au suivant") { shown = false; index++ }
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
    val scroll = remember(game, version) { ScrollState(0) }
    val gold = MaterialTheme.colorScheme.primary
    // Liseré rouge sang pour les loups et les morts.
    val blood = prompt.title.startsWith("💀") || "Loup" in prompt.title

    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
        Panel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (prompt.night) "🌙 Nuit ${game.night}" else "☀️ Jour ${game.night}",
                    Modifier.weight(1f), fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                )
                TextButton({ showBoard = true }) { Text("Joueurs") }
                TextButton(onUndo, enabled = canUndo) { Text("Annuler") }
                TextButton(onQuit) { Text("Menu") }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll), Arrangement.spacedBy(8.dp)) {
            Panel(Modifier.fillMaxWidth(), edge = if (blood) campColor(Camp.LOUPS) else gold.copy(alpha = 0.3f)) {
                Title(prompt.title, size = 28)
                Spacer(Modifier.height(8.dp))
                Text(prompt.text, fontSize = 19.sp, lineHeight = 26.sp)
                if (announce != null) TextButton({ speak(announce) }) { Text("🔊 Lire l'annonce") }
            }
            if (prompt.kind == Kind.SELECT) {
                prompt.candidates.forEach { id ->
                    val chosen = id in selected
                    Panel(
                        Modifier.fillMaxWidth().clickable {
                            if (chosen) selected.remove(id)
                            else {
                                if (prompt.max == 1) selected.clear()
                                if (selected.size < prompt.max) selected.add(id)
                            }
                        },
                        edge = if (chosen) gold else gold.copy(alpha = 0.15f),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Medallion(if (chosen) "✓" else "${id + 1}", if (chosen) gold else campColor(Camp.VILLAGE), size = 34)
                            Text(game.players[id].name, fontSize = 19.sp, fontFamily = FontFamily.Serif, color = if (chosen) gold else Color.Unspecified)
                        }
                    }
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
            title = { Text("Réservé au maître du jeu", fontFamily = FontFamily.Serif) },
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
