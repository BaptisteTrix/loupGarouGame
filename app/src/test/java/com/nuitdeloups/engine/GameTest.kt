package com.nuitdeloups.engine

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class GameTest {
    /** Cherche une graine qui distribue exactement [order] autour de la table. */
    private fun game(vararg order: Role, captain: Boolean = false): Game {
        val roles = order.toList().groupingBy { it }.eachCount()
        val names = List(order.size) { "J$it" }
        val seed = (0L..2_000_000L).first { Setups.deal(Setup(names, roles, captain, it)).players == order.toList() }
        return Game(Setup(names, roles, captain, seed))
    }

    /** Passe les écrans d'information jusqu'à l'écran dont le titre commence par [title]. */
    private fun Game.until(title: String): Prompt {
        repeat(100) {
            if (prompt.title.startsWith(title)) return prompt
            assertEquals("Écran inattendu avant « $title » : ${prompt.title} / ${prompt.text}", Kind.INFO, prompt.kind)
            submit(emptyList())
        }
        throw AssertionError("Jamais atteint : $title")
    }

    private fun Game.on(title: String, vararg answer: Int) { until(title); submit(answer.toList()) }

    @Test fun villageWinsWhenLastWolfIsVoted() {
        val g = game(Role.LOUP, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Les Loups", 1)
        g.on("Vote", 0); g.on("Condamné", 0)
        assertEquals(Kind.END, g.until("🏡").kind)
    }

    @Test fun protectorBlocksWolves() {
        val g = game(Role.LOUP, Role.SALVATEUR, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Salvateur", 2); g.on("Les Loups", 2); g.on("Vote", 2)
        assertTrue(g.players[2].alive)
        assertFalse(2 in g.until("Salvateur").candidates)
    }

    @Test fun witchSavesAndPoisons() {
        val g = game(Role.LOUP, Role.LOUP, Role.SORCIERE, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Les Loups", 3); g.on("Sorcière — potion de vie", 1); g.on("Sorcière — potion de mort", 0)
        g.on("Vote", 2)
        assertTrue(g.players[3].alive)
        assertFalse(g.players[0].alive)
    }

    @Test fun elderSurvivesOnceAndVotingHimRemovesPowers() {
        val g = game(Role.LOUP, Role.ANCIEN, Role.VOYANTE, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Voyante", 0); g.on("Les Loups", 1)
        g.on("Vote", 0)
        assertTrue(g.players[1].alive)
        g.on("Condamné", 1)
        g.on("Les Loups", 3)   // la Voyante n'est plus appelée
    }

    @Test fun hunterShootsAndLoversDie() {
        val g = game(Role.LOUP, Role.CUPIDON, Role.CHASSEUR, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Cupidon", 2, 3); g.on("Les Loups", 2)
        g.on("Chasseur", 4)
        g.until("Débat")
        assertEquals(listOf(true, true, false, false, false, true), g.players.map { it.alive })
    }

    @Test fun angelWinsOnFirstVote() {
        val g = game(Role.LOUP, Role.ANGE, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Les Loups", 2); g.on("Vote", 0); g.on("Condamné", 1)
        g.until("😇")
    }

    @Test fun piperWins() {
        val g = game(Role.LOUP, Role.FLUTISTE, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Les Loups", 2); g.on("Joueur de Flûte", 0, 3); g.on("Vote", 2)
        g.on("Les Loups", 3); g.on("Joueur de Flûte", 4)
        g.until("🪈")
    }

    @Test fun infectionTurnsTheVictim() {
        val g = game(Role.PERE_INFECT, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Les Loups", 1); g.on("Infect", 1); g.on("Vote", 2)
        assertTrue(g.players[1].alive && g.players[1].isWolf)
    }

    @Test fun idiotSurvivesTheVote() {
        val g = game(Role.LOUP, Role.IDIOT, Role.VILLAGEOIS, Role.VILLAGEOIS, Role.VILLAGEOIS)
        g.on("Les Loups", 2); g.on("Vote", 0); g.on("Condamné", 1); g.on("Les Loups", 3)
        assertTrue(g.players[1].alive)
        assertFalse(g.players[1].canVote)
    }

    @Test fun suggestionsAreValid() {
        for (n in 5..30) assertNull("$n joueurs", Setups.validate(List(n) { "J$it" }, Setups.suggest(n)))
    }

    /** Des milliers de parties aléatoires : aucune ne doit planter ni tourner sans fin, et le rejeu doit être fidèle. */
    @Test fun randomGamesTerminateAndReplay() {
        val seen = mutableSetOf<Role>()
        var played = 0
        var attempt = 0L
        while (played < 20_000) {
            val r = Random(attempt++)
            val n = r.nextInt(5, 19)
            val roles = mutableMapOf<Role, Int>()
            val cards = n + if (r.nextInt(4) == 0) 2.also { roles[Role.VOLEUR] = 1 } else 0
            roles[Role.LOUP] = r.nextInt(1, (n - 1) / 2 + 1)
            for (role in Role.entries.shuffled(r)) {
                if (role == Role.LOUP || role == Role.VOLEUR || role == Role.VILLAGEOIS) continue
                if (roles.values.sum() + role.step <= cards && r.nextBoolean()) roles[role] = role.step
            }
            val rest = cards - roles.values.sum()
            if (rest > 0) roles[Role.VILLAGEOIS] = rest
            val names = List(n) { "J$it" }
            if (Setups.validate(names, roles) != null) continue
            played++
            val setup = Setup(names, roles, r.nextBoolean(), attempt)
            val game = Game(setup)
            val answers = mutableListOf<List<Int>>()
            while (game.prompt.kind != Kind.END) {
                val p = game.prompt
                val a = when (p.kind) {
                    Kind.SELECT -> p.candidates.shuffled(r).take(r.nextInt(p.min, p.max + 1))
                    Kind.CHOICE -> listOf(r.nextInt(p.options.size))
                    else -> emptyList()
                }
                answers += a
                game.submit(a)
                assertTrue("Partie sans fin : $roles", answers.size < 5_000)
            }
            seen += roles.keys
            val replay = Game(setup)
            answers.forEach { replay.submit(it) }
            assertEquals(game.prompt, replay.prompt)
        }
        assertEquals(Role.entries.toSet(), seen)
    }
}
