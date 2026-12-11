
package com.example.brawlcoach

import java.text.Normalizer
import java.util.Locale

data class CoachRecommendation(
    val brawler: Brawler,
    val score: Int,
    val reasons: List<String>
)

object BrawlCoachAI {

    private enum class ModeType {
        GEM_GRAB, SHOWDOWN, BRAWL_BALL, BASKET,
        VOLLEY, HOCKEY, HEIST, HOT_ZONE,
        KNOCKOUT, BOUNTY, WIPEOUT, DUELS,
        PAYLOAD, BIG_GAME, BOSS_FIGHT, ROBO_RUMBLE,
        SIEGE, LONE_STAR, TAKEDOWN, HUNTERS,
        PRESENT_PLUNDER, TROPHY_THIEVES,
        HOLD_THE_TROPHY, LAST_STAND, UNKNOWN
    }

    @Volatile
    private var cachedStatsMapName = ""

    @Volatile
    private var cachedMapStats: List<BrawlProBrawlerStat> = emptyList()

    fun setMapStats(
        mapName: String,
        stats: List<BrawlProBrawlerStat>
    ) {
        cachedStatsMapName = normalize(mapName)
        cachedMapStats = stats.toList()
    }

    fun clearMapStats() {
        cachedStatsMapName = ""
        cachedMapStats = emptyList()
    }

    private fun normalize(value: String): String {
        return Normalizer.normalize(
            value.lowercase(Locale.ROOT),
            Normalizer.Form.NFD
        )
            .replace(Regex("\\p{Mn}+"), "")
            .replace("-", " ")
            .replace("_", " ")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun detectMode(modeName: String): ModeType {
        val mode = normalize(modeName)

        return when {
            mode.contains("razzia") ||
            mode.contains("gem grab") ||
            mode.contains("gemme") -> ModeType.GEM_GRAB

            mode.contains("survivant") ||
            mode.contains("showdown") ||
            mode == "solo" ||
            mode == "duo" -> ModeType.SHOWDOWN

            mode.contains("brawl ball") ||
            mode.contains("balle brawl") ||
            mode.contains("football") -> ModeType.BRAWL_BALL

            mode.contains("basket") -> ModeType.BASKET
            mode.contains("volley") -> ModeType.VOLLEY
            mode.contains("hockey") -> ModeType.HOCKEY

            mode.contains("braquage") ||
            mode.contains("heist") -> ModeType.HEIST

            mode.contains("zone reservee") ||
            mode.contains("hot zone") -> ModeType.HOT_ZONE

            mode.contains("hors jeu") ||
            mode.contains("knockout") -> ModeType.KNOCKOUT

            mode.contains("prime") ||
            mode.contains("bounty") -> ModeType.BOUNTY

            mode.contains("chasse ouverte") ||
            mode.contains("wipeout") -> ModeType.WIPEOUT

            mode.contains("duel") -> ModeType.DUELS

            mode.contains("cargaison") ||
            mode.contains("payload") -> ModeType.PAYLOAD

            mode.contains("gros jeu") ||
            mode.contains("big game") -> ModeType.BIG_GAME

            mode.contains("combat de boss") ||
            mode.contains("boss fight") -> ModeType.BOSS_FIGHT

            mode.contains("robot") ||
            mode.contains("robo rumble") -> ModeType.ROBO_RUMBLE

            mode.contains("siege") -> ModeType.SIEGE

            mode.contains("lone star") ||
            mode.contains("etoile solitaire") -> ModeType.LONE_STAR

            mode.contains("takedown") ||
            mode.contains("demolition") -> ModeType.TAKEDOWN

            mode.contains("hunters") ||
            mode.contains("chasseurs") -> ModeType.HUNTERS

            mode.contains("present plunder") ||
            mode.contains("vol de cadeaux") ||
            mode.contains("vol de present") -> ModeType.PRESENT_PLUNDER

            mode.contains("trophy thieves") ||
            mode.contains("vol de trophee") -> ModeType.TROPHY_THIEVES

            mode.contains("hold the trophy") ||
            mode.contains("tenir le trophee") -> ModeType.HOLD_THE_TROPHY

            mode.contains("last stand") ||
            mode.contains("dernier combat") -> ModeType.LAST_STAND

            else -> ModeType.UNKNOWN
        }
    }

    private fun roleOf(value: String): String {
        val role = normalize(value)

        return when {
            role.contains("tank") -> "tank"
            role.contains("assassin") -> "assassin"
            role.contains("support") -> "support"
            role.contains("controller") -> "controller"
            role.contains("marksman") -> "marksman"
            role.contains("artillery") -> "artillery"
            role.contains("damage") -> "damage"
            else -> role
        }
    }

    private fun strategicScore(
        candidate: Brawler,
        mode: ModeType
    ): Int {
        var score = 50
        val role = roleOf(candidate.className)

        val abilities = normalize(
            (candidate.gadgets + candidate.starPowers)
                .joinToString(" ") {
                    "${it.name} ${it.description}"
                }
        )

        fun add(points: Int) {
            score += points
        }

        val healing = listOf(
            "heal", "healing", "soin", "soigne", "healer"
        ).any { abilities.contains(it) }

        val shield = listOf(
            "shield", "bouclier", "protection"
        ).any { abilities.contains(it) }

        val mobility = listOf(
            "dash", "teleport", "teleportation",
            "charge", "jump", "saut"
        ).any { abilities.contains(it) }

        val control = listOf(
            "slow", "ralent", "stun",
            "etour", "immobil", "silence"
        ).any { abilities.contains(it) }

        when (mode) {
            ModeType.GEM_GRAB -> {
                if (role == "controller") add(13)
                if (role == "support") add(10)
                if (role == "marksman") add(9)
                if (role == "tank") add(5)
            }

            ModeType.SHOWDOWN -> {
                if (role == "tank" || role == "assassin") add(11)
                if (role == "damage") add(8)
                if (healing || shield) add(7)
                if (mobility) add(5)
            }

            ModeType.BRAWL_BALL,
            ModeType.PRESENT_PLUNDER,
            ModeType.TROPHY_THIEVES -> {
                if (role == "tank") add(12)
                if (role == "assassin") add(10)
                if (role == "controller") add(10)
                if (mobility) add(5)
            }

            ModeType.BASKET -> {
                if (role == "tank") add(12)
                if (role == "assassin") add(10)
                if (role == "controller") add(10)
                if (role == "support") add(5)
            }

            ModeType.VOLLEY, ModeType.HOCKEY -> {
                if (role == "controller") add(12)
                if (role == "marksman" || role == "artillery") add(10)
                if (role == "support") add(8)
            }

            ModeType.HEIST, ModeType.TAKEDOWN -> {
                if (role == "damage") add(14)
                if (role == "tank") add(9)
                if (role == "assassin") add(8)
            }

            ModeType.HOT_ZONE, ModeType.HOLD_THE_TROPHY -> {
                if (role == "controller") add(14)
                if (role == "tank") add(11)
                if (role == "support") add(9)
            }

            ModeType.KNOCKOUT,
            ModeType.BOUNTY,
            ModeType.WIPEOUT,
            ModeType.LONE_STAR -> {
                if (role == "marksman") add(13)
                if (role == "artillery") add(10)
                if (role == "controller") add(9)
            }

            ModeType.DUELS -> {
                if (role == "assassin") add(11)
                if (role == "damage") add(10)
                if (role == "tank") add(8)
            }

            ModeType.PAYLOAD, ModeType.SIEGE -> {
                if (role == "tank") add(12)
                if (role == "controller") add(11)
                if (role == "damage") add(9)
            }

            ModeType.BIG_GAME,
            ModeType.BOSS_FIGHT,
            ModeType.ROBO_RUMBLE,
            ModeType.LAST_STAND -> {
                if (role == "damage") add(13)
                if (role == "support") add(10)
                if (role == "tank") add(9)
            }

            ModeType.HUNTERS -> {
                if (role == "assassin") add(12)
                if (role == "damage") add(10)
                if (role == "marksman") add(8)
            }

            ModeType.UNKNOWN -> {
                if (role == "controller") add(8)
                if (role == "damage") add(8)
                if (role == "marksman") add(7)
                if (role == "tank") add(6)
                if (role == "support") add(6)
                if (role == "assassin") add(6)
                if (role == "artillery") add(6)
            }
        }

        if (healing) add(5)
        if (shield) add(4)
        if (control) add(4)
        if (mobility) add(3)

        return score.coerceIn(0, 100)
    }

    fun recommend(
        brawlers: List<Brawler>,
        modeName: String,
        mapName: String,
        allies: List<String>,
        enemies: List<String>,
        limit: Int = 3
    ): List<CoachRecommendation> {

        if (brawlers.isEmpty() || limit <= 0) {
            return emptyList()
        }

        // Les alliés et adversaires ne sont volontairement pas utilisés.
        val mode = detectMode(modeName)
        val normalizedMapName = normalize(mapName)

        val statsForCurrentMap =
            if (
                normalizedMapName.isNotBlank() &&
                normalizedMapName == cachedStatsMapName
            ) {
                cachedMapStats
            } else {
                emptyList()
            }

        val statsByBrawler = statsForCurrentMap
            .filter { it.picks > 0 }
            .associateBy { normalize(it.name) }

        val hasMapStats = statsByBrawler.isNotEmpty()

        val recommendations = brawlers.mapNotNull { candidate ->

            val strategic = strategicScore(candidate, mode)
            val stats = statsByBrawler[normalize(candidate.name)]

            if (hasMapStats && stats == null) {
                return@mapNotNull null
            }

            val reasons = mutableListOf<String>()

            val finalScore = if (stats != null) {
                val winRate = stats.winRate.coerceIn(0.0, 100.0)
                val starRate = stats.starPlayerRate.coerceIn(0.0, 100.0)

                // Les victoires comptent davantage que le taux de joueur vedette.
                val performance = (winRate * 0.80) + (starRate * 0.20)

                // Réduit l'influence des statistiques avec peu de sélections.
                val confidence =
                    stats.picks.toDouble() /
                        (stats.picks.toDouble() + 500.0)

                val reliablePerformance =
                    50.0 + ((performance - 50.0) * confidence)

                // Les statistiques de la carte restent prioritaires.
                val score =
                    (reliablePerformance * 0.90 + strategic * 0.10)
                        .toInt()
                        .coerceIn(0, 100)

                reasons.add(
                    "Victoires sur cette carte : ${"%.1f".format(Locale.FRANCE, winRate)} %"
                )
                reasons.add(
                    "Joueur vedette : ${"%.1f".format(Locale.FRANCE, starRate)} %"
                )
                reasons.add("Sélections : ${stats.picks}")

                score
            } else {
                reasons.add("Classement stratégique : statistiques de carte indisponibles")
                strategic
            }

            if (mapName.isNotBlank()) {
                reasons.add("Carte : $mapName")
            } else {
                reasons.add("Carte non reconnue")
            }

            CoachRecommendation(
                brawler = candidate,
                score = finalScore,
                reasons = reasons
            )
        }

        return recommendations
            .sortedWith(
                compareByDescending<CoachRecommendation> { it.score }
                    .thenBy { it.brawler.name }
            )
            .take(limit)
    }
}
