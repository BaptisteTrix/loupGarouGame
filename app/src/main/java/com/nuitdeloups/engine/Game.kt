package com.nuitdeloups.engine

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine

class Player(val id: Int, val name: String, var role: Role) {
    var alive = true
    var turned = false      // devenu loup (infecté, chien-loup, enfant sauvage)
    var lover = false
    var charmed = false
    var doused = false
    var canVote = true
    var idiotRevealed = false
    val isWolf get() = turned || role.camp == Camp.LOUPS
}

enum class Kind { INFO, SELECT, CHOICE, END }

/** Ce que le maître du jeu voit à l'écran. La réponse est une liste d'identifiants ou d'index d'option. */
data class Prompt(
    val kind: Kind,
    val title: String,
    val text: String,
    val candidates: List<Int> = emptyList(),
    val min: Int = 0,
    val max: Int = 0,
    val options: List<String> = emptyList(),
    val night: Boolean = false,
)

private enum class Cause { LOUPS, POISON, VOTE, CHASSEUR, CHAGRIN, BOUC, TETANOS, FEU }

private class GameOver(val title: String, val text: String) : Exception()

/**
 * Déroulement complet d'une partie. Le moteur est déterministe : rejouer les mêmes réponses
 * sur le même [Setup] redonne la même partie (sauvegarde et annulation).
 */
class Game(val setup: Setup) {
    private val deal = Setups.deal(setup)
    val players: List<Player> = setup.names.mapIndexed { i, n -> Player(i, n, deal.players[i]) }
    var captain: Player? = null
        private set
    var night = 0
        private set
    var isNight = true
        private set

    lateinit var prompt: Prompt
        private set
    private var waiting: Continuation<List<Int>>? = null
    private var failure: Throwable? = null

    private val actorCards = deal.actorCards.toMutableList()
    private var acting: Role? = null
    private var powersLost = false
    private var healUsed = false
    private var poisonUsed = false
    private var infectUsed = false
    private var elderLife = true
    private var foxLost = false
    private var judgeUsed = false
    private var lastProtected: Int? = null
    private var model: Int? = null
    private var rusty: Int? = null
    private var sect: Set<Int> = emptySet()
    private var voters: Set<Int>? = null
    private var spirit = 0

    init {
        val script: suspend () -> Unit = {
            try {
                run()
            } catch (end: GameOver) {
                ask(Prompt(Kind.END, end.title, end.text))
            }
        }
        script.startCoroutine(Continuation(EmptyCoroutineContext) { result -> failure = result.exceptionOrNull() })
        failure?.let { throw it }
    }

    fun submit(answer: List<Int>) {
        val p = prompt
        when (p.kind) {
            Kind.END -> return
            Kind.INFO -> Unit
            Kind.SELECT -> require(answer.size in p.min..p.max && answer.distinct().size == answer.size && answer.all { it in p.candidates }) { "Sélection invalide" }
            Kind.CHOICE -> require(answer.size == 1 && answer[0] in p.options.indices) { "Choix invalide" }
        }
        val c = waiting ?: return
        waiting = null
        c.resume(answer)
        failure?.let { throw it }
    }

    // ---------- Outils ----------

    private suspend fun ask(p: Prompt): List<Int> {
        prompt = p.copy(night = isNight)
        return suspendCoroutine { waiting = it }
    }

    private suspend fun info(title: String, text: String) { ask(Prompt(Kind.INFO, title, text)) }

    private suspend fun select(title: String, text: String, from: List<Player>, min: Int = 1, max: Int = 1): List<Player> {
        if (from.isEmpty()) return emptyList()
        val top = max.coerceAtMost(from.size)
        return ask(Prompt(Kind.SELECT, title, text, from.map { it.id }, min.coerceAtMost(top), top)).map { players[it] }
    }

    private suspend fun choose(title: String, text: String, vararg options: String): Int =
        ask(Prompt(Kind.CHOICE, title, text, options = options.toList()))[0]

    private val alive get() = players.filter { it.alive }

    private fun lostPower(role: Role) = powersLost && role.camp == Camp.VILLAGE

    /** Joueur vivant qui détient actuellement ce pouvoir (sa carte ou celle jouée par le Comédien). */
    private fun holder(role: Role): Player? =
        if (lostPower(role)) null
        else alive.firstOrNull { it.role == role } ?: alive.firstOrNull { it.role == Role.COMEDIEN && acting == role }

    private fun has(p: Player, role: Role) =
        !lostPower(role) && (p.role == role || (p.role == Role.COMEDIEN && acting == role))

    private fun named(list: List<Player>) = list.joinToString(", ") { it.name }

    private fun neighbour(of: Player, direction: Int): Player? {
        for (i in 1 until players.size) {
            val p = players[Math.floorMod(of.id + direction * i, players.size)]
            if (p.alive) return p
        }
        return null
    }

    // ---------- Boucle principale ----------

    private suspend fun run() {
        players.filter { it.role == Role.VILLAGEOIS_VILLAGEOIS }.forEach {
            info("Villageois-Villageois", "Annoncez à tous : ${it.name} est un Villageois-Villageois, son innocence est certaine.")
        }
        while (true) {
            night++
            isNight = true
            val dawn = nightPhase()
            isNight = false
            morning(dawn)
            day()
            checkWinner()
        }
    }

    // ---------- Nuit ----------

    private class Night {
        var protected: Int? = null
        val attacked = mutableListOf<Player>()   // victimes des loups
        val saved = mutableSetOf<Int>()
        val others = mutableListOf<Pair<Player, Cause>>()
        var cursed: Player? = null
        var question: String? = null
    }

    private suspend fun nightPhase(): Night {
        val n = Night()
        acting = null
        info("Nuit $night", "Le village s'endort. Tout le monde ferme les yeux.")
        if (night == 1) thief()
        actor()
        if (night == 1) firstNight()
        protector(n)
        seer()
        wolves(n)
        witch(n)
        gypsy(n)
        fox()
        raven(n)
        pyromaniac(n)
        piper()
        if (night > 1 && night % 2 == 1) siblings()
        return n
    }

    private suspend fun firstNight() {
        holder(Role.CUPIDON)?.let { cupid ->
            val pair = select("Cupidon", "${cupid.name} (Cupidon) désigne les deux amoureux.", alive, 2, 2)
            pair.forEach { it.lover = true }
            info("Les Amoureux", "Touchez l'épaule de ${pair.joinToString(" et ") { it.name }}. Ils se réveillent, se reconnaissent et se rendorment.")
        }
        holder(Role.ENFANT_SAUVAGE)?.let { child ->
            model = select("Enfant Sauvage", "${child.name} choisit son modèle.", alive - child).firstOrNull()?.id
        }
        holder(Role.CHIEN_LOUP)?.let { dog ->
            if (choose("Chien-Loup", "${dog.name} choisit son camp.", "Rester villageois", "Rejoindre la meute") == 1) dog.turned = true
        }
        siblings()
        alive.firstOrNull { it.role == Role.SECTAIRE }?.let { s ->
            val group = select(
                "Abominable Sectaire",
                "Divisez le village en deux groupes selon un critère visible (lunettes, côté de la table…). " +
                    "Sélectionnez les autres joueurs du groupe de ${s.name}.",
                players - s, 0, players.size - 2,
            )
            sect = (group + s).map { it.id }.toSet()
        }
    }

    private suspend fun thief() {
        val thief = holder(Role.VOLEUR) ?: return
        val cards = deal.thiefCards
        if (cards.size < 2) return
        val mustTake = cards.all { it.camp == Camp.LOUPS }
        val options = cards.map { "Prendre : ${it.label}" } + if (mustTake) emptyList() else listOf("Garder sa carte")
        val c = choose(
            "Voleur",
            "Montrez à ${thief.name} les deux cartes : ${cards.joinToString(" et ") { it.label }}." +
                if (mustTake) " Deux loups : l'échange est obligatoire." else "",
            *options.toTypedArray(),
        )
        if (c < cards.size) thief.role = cards[c]
    }

    private suspend fun siblings() {
        for (role in listOf(Role.SOEURS, Role.FRERES)) {
            val group = alive.filter { it.role == role }
            if (group.size > 1 && !powersLost) info(role.label, "${named(group)} se réveillent, se concertent en silence puis se rendorment.")
        }
    }

    private suspend fun actor() {
        val actor = alive.firstOrNull { it.role == Role.COMEDIEN } ?: return
        if (powersLost || actorCards.isEmpty()) return
        val c = choose(
            "Comédien", "${actor.name} peut jouer un pouvoir cette nuit.",
            *(actorCards.map { it.label } + "Aucun").toTypedArray(),
        )
        if (c < actorCards.size) acting = actorCards.removeAt(c)
    }

    private suspend fun protector(n: Night) {
        val s = holder(Role.SALVATEUR)
        if (s == null) { lastProtected = null; return }
        val target = select("Salvateur", "${s.name} protège un joueur.", alive.filter { it.id != lastProtected }, 0, 1).firstOrNull()
        n.protected = target?.id
        lastProtected = target?.id
    }

    private suspend fun seer() {
        val seer = holder(Role.VOYANTE) ?: return
        val t = select("Voyante", "${seer.name} désigne le joueur à sonder.", alive - seer).firstOrNull() ?: return
        val extra = if (t.turned) "\nC'est désormais un Loup-Garou." else ""
        info("Vision", "Montrez à la Voyante : ${t.name} est ${t.role.icon} ${t.role.label}.$extra")
    }

    private fun protectedFrom(n: Night, p: Player) = n.protected == p.id && p.role != Role.PETITE_FILLE

    private suspend fun wolves(n: Night) {
        val pack = alive.filter { it.isWolf }
        if (pack.isEmpty()) return
        val loverWolf = pack.any { it.lover }
        val prey = alive.filter { !it.isWolf && !(loverWolf && it.lover) }
        val girl = holder(Role.PETITE_FILLE)?.let { "\n👧 ${it.name} (Petite Fille) peut espionner." } ?: ""
        val victim = select("Les Loups-Garous", "La meute (${named(pack)}) désigne sa victime.$girl", prey, 0, 1).firstOrNull()
        if (victim != null) {
            var infected = false
            val father = alive.firstOrNull { it.role == Role.PERE_INFECT }
            if (father != null && !infectUsed && !protectedFrom(n, victim)) {
                if (choose("Infect Père des Loups", "${father.name} veut-il infecter ${victim.name} au lieu de le dévorer ?", "Non", "Oui, infecter") == 1) {
                    infectUsed = true
                    infected = true
                    if (victim.role == Role.ANCIEN) elderLife = false
                    victim.turned = true
                    info("Infection", "Touchez discrètement ${victim.name} : il est désormais Loup-Garou et garde ses pouvoirs.")
                }
            }
            if (!infected) n.attacked += victim
        }

        val big = alive.firstOrNull { it.role == Role.GRAND_MECHANT_LOUP }
        val noWolfDead = players.none { !it.alive && it.isWolf }
        if (big != null && noWolfDead) {
            select("Grand Méchant Loup", "${big.name} dévore une seconde victime.", prey.filter { it != victim && !it.isWolf }, 0, 1)
                .firstOrNull()?.let { n.attacked += it }
        }

        val white = alive.firstOrNull { it.role == Role.LOUP_BLANC }
        if (white != null && night % 2 == 0) {
            select("Loup-Garou Blanc", "${white.name} peut éliminer un autre loup.", alive.filter { it.isWolf && it != white }, 0, 1)
                .firstOrNull()?.let { n.others += it to Cause.LOUPS }
        }
    }

    private suspend fun witch(n: Night) {
        val w = holder(Role.SORCIERE) ?: return
        if (healUsed && poisonUsed) {
            info("Sorcière", "Appelez la Sorcière comme d'habitude : elle n'a plus de potion.")
            return
        }
        if (!healUsed) {
            for (v in n.attacked) {
                if (healUsed) break
                if (choose("Sorcière — potion de vie", "${w.name}, les loups ont attaqué ${v.name}. Le sauver ?", "Non", "Oui, sauver") == 1) {
                    healUsed = true
                    n.saved += v.id
                }
            }
        }
        if (!poisonUsed) {
            select("Sorcière — potion de mort", "${w.name} peut empoisonner un joueur (ou personne).", alive - w, 0, 1)
                .firstOrNull()?.let { poisonUsed = true; n.others += it to Cause.POISON }
        }
    }

    private val questions = listOf(
        "Y a-t-il au moins un Loup-Garou parmi les hommes ?",
        "Y a-t-il au moins un Loup-Garou parmi les femmes ?",
        "La Voyante est-elle encore en vie ?",
        "Deux Loups-Garous sont-ils assis côte à côte ?",
        "Le village a-t-il éliminé un innocent au dernier vote ?",
    )

    private suspend fun gypsy(n: Night) {
        val g = holder(Role.GITANE) ?: return
        if (spirit >= questions.size || players.all { it.alive }) return
        if (choose("Gitane", "${g.name} veut-elle invoquer les esprits ?", "Non", "Oui") == 1) n.question = questions[spirit++]
    }

    private suspend fun fox() {
        val f = holder(Role.RENARD) ?: return
        if (foxLost) return
        val t = select("Renard", "${f.name} flaire un joueur et ses deux voisins (ou passe).", alive, 0, 1).firstOrNull() ?: return
        val smelled = listOfNotNull(neighbour(t, -1), t, neighbour(t, 1)).distinct()
        if (smelled.any { it.isWolf }) info("Flair", "Faites OUI de la tête : un loup est parmi ${named(smelled)}.")
        else {
            foxLost = true
            info("Flair", "Faites NON de la tête : aucun loup parmi ${named(smelled)}. Le Renard perd son flair.")
        }
    }

    private suspend fun raven(n: Night) {
        val r = holder(Role.CORBEAU) ?: return
        n.cursed = select("Corbeau", "${r.name} peut maudire un joueur.", alive, 0, 1).firstOrNull()
    }

    private suspend fun pyromaniac(n: Night) {
        val p = alive.firstOrNull { it.role == Role.PYROMANE } ?: return
        val dry = alive.filter { !it.doused && it != p }
        when (choose("Pyromane", "Que fait ${p.name} ?", "Arroser d'essence", "Mettre le feu", "Rien")) {
            0 -> select("Pyromane — essence", "Qui arroser ? (deux au maximum)", dry, 1, 2).forEach { it.doused = true }
            1 -> alive.filter { it.doused && it != p }.forEach { n.others += it to Cause.FEU }
        }
    }

    private suspend fun piper() {
        val f = alive.firstOrNull { it.role == Role.FLUTISTE && !it.turned } ?: return
        val free = alive.filter { !it.charmed && it != f }
        select("Joueur de Flûte", "${f.name} charme deux joueurs.", free, 2, 2).forEach { it.charmed = true }
        val charmed = alive.filter { it.charmed }
        if (charmed.isNotEmpty()) info("Les Charmés", "Réveillez les charmés : ${named(charmed)}. Ils se reconnaissent et se rendorment.")
    }

    // ---------- Matin et jour ----------

    private suspend fun morning(n: Night) {
        val tetanus = rusty?.let { players[it] }
        rusty = null
        val deaths = mutableListOf<Pair<Player, Cause>>()
        for (v in n.attacked) {
            if (protectedFrom(n, v) || v.id in n.saved) continue
            if (v.role == Role.ANCIEN && elderLife) { elderLife = false; continue }
            deaths += v to Cause.LOUPS
        }
        deaths += n.others
        if (tetanus != null) deaths += tetanus to Cause.TETANOS
        val dying = deaths.filter { it.first.alive }.distinctBy { it.first }
        info("Le jour se lève", if (dying.isEmpty()) "Tout le monde ouvre les yeux. Personne n'est mort cette nuit !" else "Tout le monde ouvre les yeux… sauf les victimes de la nuit.")
        kill(dying)
        checkPiper()

        val tamer = holder(Role.MONTREUR_OURS)
        if (tamer != null && (tamer.turned || listOfNotNull(neighbour(tamer, -1), neighbour(tamer, 1)).any { it.isWolf })) {
            info("🐻 Grrr !", "L'ours grogne ! Annoncez-le au village.")
        }
        n.cursed?.takeIf { it.alive }?.let { info("🐦‍⬛ Le Corbeau", "${it.name} a deux voix contre lui pour le vote d'aujourd'hui.") }
        n.question?.let { info("🃏 Les esprits", "Posez à un joueur mort : « $it » Il répond par oui ou non.") }
    }

    private suspend fun day() {
        if (setup.captain && night == 1 && captain == null) {
            captain = select("Élection du Capitaine", "Le village élit son Capitaine (sa voix compte double).", alive).firstOrNull()
        }
        info("Débat", "Le village débat et cherche les Loups-Garous.")
        vote()
        val judge = holder(Role.JUGE)
        if (judge != null && !judgeUsed) {
            if (choose("Juge Bègue", "${judge.name} a-t-il fait son signe secret pour un second vote ?", "Non", "Oui") == 1) {
                judgeUsed = true
                vote()
            }
        }
    }

    private suspend fun vote() {
        // La restriction du Bouc Émissaire ne vaut que pour un seul vote.
        val restriction = voters
        voters = null
        val allowed = alive.filter { it.canVote && (restriction == null || it.id in restriction) }
        val notes = buildString {
            if (restriction != null) append("\nSeuls peuvent voter : ${named(allowed)}.")
            val mute = alive.filter { !it.canVote }
            if (mute.isNotEmpty()) append("\nSans droit de vote : ${named(mute)}.")
            captain?.let { append("\nCapitaine : ${it.name} (voix double).") }
        }
        val targets = alive.filter { !it.idiotRevealed }
        when (choose("Vote du village", "Procédez au vote.$notes", "Un joueur est désigné", "Égalité", "Personne n'est éliminé")) {
            0 -> select("Condamné", "Qui le village élimine-t-il ?", targets).firstOrNull()?.let { condemn(it) }
            1 -> tie(targets)
        }
    }

    private suspend fun tie(targets: List<Player>) {
        val goat = holder(Role.BOUC_EMISSAIRE)
        if (goat != null) {
            info("Bouc Émissaire", "Égalité : ${goat.name}, le Bouc Émissaire, est sacrifié.")
            // Choix fait avant la mort, qui peut terminer la partie ou déclencher d'autres morts.
            voters = select("Choix du Bouc", "${goat.name} choisit qui pourra voter au prochain vote.", alive - goat, 1, players.size).map { it.id }.toSet()
            kill(listOf(goat to Cause.BOUC))
        } else {
            val c = captain
            if (c != null) select("Égalité", "Le Capitaine ${c.name} tranche.", targets, 0, 1).firstOrNull()?.let { condemn(it) }
            else info("Égalité", "Personne n'est éliminé.")
        }
    }

    private suspend fun condemn(victim: Player) {
        val maid = holder(Role.SERVANTE)
        if (maid != null && maid != victim && !maid.lover) {
            if (choose("Servante Dévouée", "Avant de révéler la carte de ${victim.name} : ${maid.name} se dévoile-t-elle ?", "Non", "Oui") == 1) {
                val taken = victim.role
                victim.role = Role.SERVANTE
                maid.role = taken
                maid.turned = victim.turned
                maid.charmed = false
                maid.doused = false
                maid.canVote = true
                when (taken) {
                    Role.SORCIERE -> { healUsed = false; poisonUsed = false }
                    Role.RENARD -> foxLost = false
                    Role.ANCIEN -> elderLife = true
                    Role.JUGE -> judgeUsed = false
                    Role.PERE_INFECT -> infectUsed = false
                    else -> Unit
                }
                info("Nouveau rôle", "${maid.name} prend secrètement la carte de ${victim.name} : ${taken.label}.")
            }
        }
        if (victim.role == Role.IDIOT && !lostPower(Role.IDIOT) && !victim.idiotRevealed) {
            victim.idiotRevealed = true
            victim.canVote = false
            info("Idiot du Village", "${victim.name} est l'Idiot du Village : il survit mais ne votera plus.")
            if (captain == victim) captain = null
            return
        }
        kill(listOf(victim to Cause.VOTE))
    }

    // ---------- Morts et victoire ----------

    private suspend fun kill(initial: List<Pair<Player, Cause>>) {
        val queue = ArrayDeque(initial)
        val shooters = mutableListOf<Player>()
        var angel: Player? = null
        var successionNeeded = false
        while (queue.isNotEmpty() || shooters.isNotEmpty()) {
            if (queue.isEmpty()) {
                val h = shooters.removeAt(0)
                select("Chasseur", "${h.name} était Chasseur : il tire sur un joueur.", alive)
                    .firstOrNull()?.let { queue.add(it to Cause.CHASSEUR) }
                continue
            }
            val (p, cause) = queue.removeFirst()
            if (!p.alive) continue
            val shoots = has(p, Role.CHASSEUR)
            val rusted = has(p, Role.CHEVALIER)
            p.alive = false
            val became = if (p.turned) " (devenu Loup-Garou)" else ""
            val why = when (cause) {
                Cause.CHAGRIN -> "meurt de chagrin"
                Cause.VOTE -> "est éliminé par le village"
                else -> "est mort"
            }
            info("💀 ${p.name}", "${p.name} $why.\nC'était : ${p.role.icon} ${p.role.label}$became.")

            if (p.role == Role.ANGE && night == 1 && (cause == Cause.LOUPS || cause == Cause.VOTE)) angel = p
            if (p.lover) alive.filter { it.lover }.forEach { queue.add(it to Cause.CHAGRIN) }
            if (p.role == Role.ANCIEN && !powersLost && (cause == Cause.VOTE || cause == Cause.POISON || cause == Cause.CHASSEUR)) {
                powersLost = true
                info("L'Ancien est mort", "Le village a tué son Ancien : tous les villageois perdent leurs pouvoirs.")
            }
            if (shoots) shooters += p
            if (rusted && cause == Cause.LOUPS) {
                rusty = (1 until players.size).map { players[(p.id + it) % players.size] }.firstOrNull { it.alive && it.isWolf }?.id
            }
            if (model == p.id) {
                alive.firstOrNull { it.role == Role.ENFANT_SAUVAGE && !it.turned }?.let {
                    it.turned = true
                    info("Enfant Sauvage", "Secrètement : ${it.name} a perdu son modèle et devient Loup-Garou.")
                }
            }
            if (captain == p) { captain = null; successionNeeded = true }
            if (powersLost) shooters.clear()
        }
        angel?.let { throw GameOver("😇 L'Ange a gagné !", "${it.name} a été éliminé dès le début.") }
        checkWinner()
        if (successionNeeded) captain = select("Succession", "Le Capitaine mourant désigne son successeur.", alive).firstOrNull()
    }

    private fun checkPiper() {
        val piper = alive.firstOrNull { it.role == Role.FLUTISTE && !it.turned } ?: return
        if (alive.size > 1 && alive.all { it == piper || it.charmed }) throw GameOver("🪈 Le Joueur de Flûte a gagné !", "${piper.name} a charmé tout le village.")
    }

    private fun checkWinner() {
        val left = alive
        if (left.isEmpty()) throw GameOver("Personne ne gagne", "Le village est désert.")
        val wolves = left.filter { it.isWolf }
        if (left.size == 2 && left.all { it.lover }) {
            val mixed = wolves.size == 1 || left.any { it.role.camp == Camp.SOLITAIRE }
            if (mixed) throw GameOver("💘 Les Amoureux ont gagné !", named(left))
        }
        if (left.size == 1) {
            val p = left[0]
            if (p.role == Role.LOUP_BLANC) throw GameOver("🤍 Le Loup-Garou Blanc a gagné !", p.name)
            if (p.role == Role.PYROMANE && !p.turned) throw GameOver("🔥 Le Pyromane a gagné !", p.name)
            if (p.role == Role.FLUTISTE && !p.turned) throw GameOver("🪈 Le Joueur de Flûte a gagné !", p.name)
        }
        checkPiper()
        left.firstOrNull { it.role == Role.SECTAIRE && !it.turned }?.let { s ->
            val own = s.id in sect
            if (sect.isNotEmpty() && left.all { (it.id in sect) == own }) throw GameOver("🕯️ Le Sectaire a gagné !", "${s.name} a purgé le groupe opposé.")
        }
        if (wolves.size == left.size) throw GameOver("🐺 Les Loups-Garous ont gagné !", "La meute a dévoré le village : ${named(players.filter { it.isWolf })}.")
        if (wolves.isEmpty() && left.none { it.role == Role.PYROMANE }) throw GameOver("🏡 Le Village a gagné !", "Tous les Loups-Garous sont éliminés. Survivants : ${named(left)}.")
    }
}
