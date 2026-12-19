package com.nuitdeloups.engine

import kotlin.random.Random

/** Composition choisie avant la distribution. */
data class Setup(
    val names: List<String>,
    val roles: Map<Role, Int>,
    val captain: Boolean,
    val seed: Long,
)

/** Cartes distribuées : [players] dans l'ordre de la table, plus les cartes mises de côté. */
data class Deal(val players: List<Role>, val thiefCards: List<Role>, val actorCards: List<Role>)

object Setups {
    const val MIN_PLAYERS = 5

    private val mustBeDealt = setOf(Role.SOEURS, Role.FRERES, Role.VOLEUR)

    private val actorPool = listOf(Role.VOYANTE, Role.SALVATEUR, Role.SORCIERE, Role.RENARD, Role.CORBEAU, Role.CHASSEUR)

    fun cardsNeeded(players: Int, roles: Map<Role, Int>) =
        players + if ((roles[Role.VOLEUR] ?: 0) > 0) 2 else 0

    /** Retourne un message d'erreur, ou null si la composition est jouable. */
    fun validate(names: List<String>, roles: Map<Role, Int>): String? {
        if (names.size < MIN_PLAYERS) return "Il faut au moins $MIN_PLAYERS joueurs."
        if (names.map { it.trim().lowercase() }.distinct().size != names.size) return "Deux joueurs portent le même nom."
        val total = roles.values.sum()
        val needed = cardsNeeded(names.size, roles)
        if (total != needed) return "Il faut $needed cartes, vous en avez $total."
        val wolves = roles.entries.filter { it.key.camp == Camp.LOUPS }.sumOf { it.value }
        if (wolves == 0) return "Il faut au moins un Loup-Garou."
        if (wolves * 2 >= names.size) return "Il y a trop de Loups-Garous."
        // Il faut garder chez les joueurs la place d'au moins un loup.
        val fixed = mustBeDealt.sumOf { roles[it] ?: 0 }
        if (fixed >= names.size) return "Trop peu de joueurs pour les Sœurs, les Frères et le Voleur réunis."
        roles.forEach { (role, n) ->
            if (n > role.max || n % role.step != 0) return "Nombre incorrect pour ${role.label}."
        }
        return null
    }

    /** Composition équilibrée proposée par défaut. */
    fun suggest(players: Int): Map<Role, Int> {
        val wolves = when {
            players < 8 -> 1
            players < 12 -> 2
            players < 18 -> 3
            else -> 4
        }
        val specials = listOf(Role.VOYANTE, Role.SORCIERE, Role.CHASSEUR, Role.CUPIDON, Role.PETITE_FILLE, Role.SALVATEUR, Role.ANCIEN)
        val chosen = specials.take((players - wolves - 1).coerceIn(0, specials.size))
        val result = LinkedHashMap<Role, Int>()
        result[Role.LOUP] = wolves
        chosen.forEach { result[it] = 1 }
        val rest = players - wolves - chosen.size
        if (rest > 0) result[Role.VILLAGEOIS] = rest
        return result
    }

    fun deal(setup: Setup): Deal {
        val random = Random(setup.seed)
        val deck = setup.roles.flatMap { (role, n) -> List(n) { role } }.shuffled(random).toMutableList()
        val n = setup.names.size
        fun swap(i: Int, j: Int) { deck[i] = deck[j].also { deck[j] = deck[i] } }
        // Sœurs, Frères et Voleur doivent être chez des joueurs, pas dans les cartes de côté.
        for (i in n until deck.size) {
            if (deck[i] in mustBeDealt) swap(i, (0 until n).filter { deck[it] !in mustBeDealt }.random(random))
        }
        // Au moins un loup doit être en jeu dès la distribution.
        if (deck.take(n).none { it.camp == Camp.LOUPS }) {
            val wolf = (n until deck.size).first { deck[it].camp == Camp.LOUPS }
            swap(wolf, (0 until n).filter { deck[it] !in mustBeDealt }.random(random))
        }
        val actor = if (Role.COMEDIEN in deck) {
            actorPool.filter { (setup.roles[it] ?: 0) == 0 }.shuffled(random).take(3)
        } else emptyList()
        return Deal(deck.take(n), deck.drop(n), actor)
    }
}
