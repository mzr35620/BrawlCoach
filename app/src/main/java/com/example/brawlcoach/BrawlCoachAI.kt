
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
    private var cachedStatsMapName: String = ""

    @Volatile
    private var cachedMapStats: List<BrawlProBrawlerStat> = emptyList()

    /**
     * Appelé après la récupération des statistiques BrawlPro.
     */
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

        val mode = detectMode(modeName)

        val allyBrawlers = allies.mapNotNull { name ->
            brawlers.find {
                normalize(it.name) == normalize(name)
            }
        }

        val enemyBrawlers = enemies.mapNotNull { name ->
            brawlers.find {
                normalize(it.name) == normalize(name)
            }
        }

        val allyRoles = allyBrawlers.map {
            roleOf(it.className)
        }

        val enemyRoles = enemyBrawlers.map {
            roleOf(it.className)
        }

        val allyNames = allyBrawlers.map {
            normalize(it.name)
        }

        val enemyNames = enemyBrawlers.map {
            normalize(it.name)
        }

        // Les statistiques ne sont utilisées que pour la carte chargée.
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

        val statsByBrawler = statsForCurrentMap.associateBy {
            normalize(it.name)
        }

        return brawlers
            .filter { candidate ->
                normalize(candidate.name) !in allyNames &&
                    normalize(candidate.name) !in enemyNames
            }
            .map { candidate ->

                var strategicScore = 50
                val reasons = mutableListOf<String>()

                val role = roleOf(candidate.className)

                val abilities = normalize(
                    (candidate.gadgets + candidate.starPowers)
                        .joinToString(" ") {
                            "${it.name} ${it.description}"
                        }
                )

                fun add(points: Int, reason: String) {
                    strategicScore += points
                    reasons.add(reason)
                }

                val tank = role == "tank"
                val assassin = role == "assassin"
                val support = role == "support"
                val controller = role == "controller"
                val marksman = role == "marksman"
                val damage = role == "damage"
                val artillery = role == "artillery"

                val healing = listOf(
                    "heal", "healing", "soin",
                    "soigne", "healer"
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

                // STRATEGIE PAR MODE

                when (mode) {

                    ModeType.GEM_GRAB -> {
                        if (controller) add(13, "Contrôle du centre")
                        if (support) add(10, "Soutien du porteur de gemmes")
                        if (marksman) add(9, "Pression à distance")
                        if (tank) add(5, "Capacité à contester le centre")
                    }

                    ModeType.SHOWDOWN -> {
                        if (tank || assassin) add(11, "Efficace en combat rapproché")
                        if (damage) add(8, "Bon potentiel de combat")
                        if (healing || shield) add(7, "Meilleure survie")
                        if (mobility) add(5, "Mobilité pour se repositionner")
                    }

                    ModeType.BRAWL_BALL,
                    ModeType.PRESENT_PLUNDER,
                    ModeType.TROPHY_THIEVES -> {
                        if (tank) add(12, "Résistance pour avancer")
                        if (assassin) add(10, "Mobilité offensive")
                        if (controller) add(10, "Contrôle des accès à l'objectif")
                        if (mobility) add(5, "Mobilité utile pour l'objectif")
                    }

                    ModeType.BASKET -> {
                        if (tank) add(12, "Résistance près du panier")
                        if (assassin) add(10, "Mobilité offensive")
                        if (controller) add(10, "Contrôle de la zone")
                        if (support) add(5, "Soutien des coéquipiers")
                    }

                    ModeType.VOLLEY,
                    ModeType.HOCKEY -> {
                        if (controller) add(12, "Contrôle de la zone de jeu")
                        if (marksman || artillery) add(10, "Pression à distance")
                        if (support) add(8, "Soutien de l'équipe")
                    }

                    ModeType.HEIST,
                    ModeType.TAKEDOWN -> {
                        if (damage) add(14, "Potentiel de dégâts sur l'objectif")
                        if (tank) add(9, "Avancée sous pression")
                        if (assassin) add(8, "Attaque rapide")
                    }

                    ModeType.HOT_ZONE,
                    ModeType.HOLD_THE_TROPHY -> {
                        if (controller) add(14, "Contrôle de la zone")
                        if (tank) add(11, "Capacité à tenir la position")
                        if (support) add(9, "Soutien des alliés")
                    }

                    ModeType.KNOCKOUT,
                    ModeType.BOUNTY,
                    ModeType.WIPEOUT,
                    ModeType.LONE_STAR -> {
                        if (marksman) add(13, "Efficace à distance")
                        if (artillery) add(10, "Pression à longue portée")
                        if (controller) add(9, "Contrôle des déplacements")
                    }

                    ModeType.DUELS -> {
                        if (assassin) add(11, "Potentiel en duel")
                        if (damage) add(10, "Capacité à éliminer rapidement")
                        if (tank) add(8, "Résistance en combat")
                    }

                    ModeType.PAYLOAD,
                    ModeType.SIEGE -> {
                        if (tank) add(12, "Résistance pour accompagner l'objectif")
                        if (controller) add(11, "Contrôle du parcours")
                        if (damage) add(9, "Pression offensive")
                    }

                    ModeType.BIG_GAME,
                    ModeType.BOSS_FIGHT,
                    ModeType.ROBO_RUMBLE,
                    ModeType.LAST_STAND -> {
                        if (damage) add(13, "Potentiel de dégâts")
                        if (support) add(10, "Soutien de l'équipe")
                        if (tank) add(9, "Bonne résistance")
                    }

                    ModeType.HUNTERS -> {
                        if (assassin) add(12, "Mobilité pour chasser")
                        if (damage) add(10, "Capacité d'élimination")
                        if (marksman) add(8, "Pression à distance")
                    }

                    ModeType.UNKNOWN -> {
                        if (controller) add(8, "Profil polyvalent")
                        if (damage) add(8, "Bon potentiel offensif")
                        if (marksman) add(7, "Pression à distance")
                        if (tank) add(6, "Résistance")
                        if (support) add(6, "Soutien")
                        if (assassin) add(6, "Mobilité offensive")
                        if (artillery) add(6, "Pression de zone")
                    }
                }

                // CAPACITES

                if (healing) add(5, "Capacité de soin")
                if (shield) add(4, "Capacité défensive")
                if (control) add(4, "Capacité de contrôle")
                if (mobility) add(3, "Capacité de mobilité")

                // COMPLEMENTARITE DES ALLIES

                if (allyRoles.isNotEmpty()) {

                    val sameRole = allyRoles.count {
                        it == role
                    }

                    if (sameRole == 0) {
                        add(6, "Complète les rôles de l'équipe")
                    } else if (sameRole >= 2) {
                        strategicScore -= 5
                        reasons.add("Rôle déjà très présent dans l'équipe")
                    }

                    if (support && allyRoles.none { it == "support" }) {
                        add(3, "Apporte un soutien supplémentaire")
                    }

                    if (tank && allyRoles.none { it == "tank" }) {
                        add(3, "Apporte une ligne de front")
                    }
                }

                // EQUILIBRE FACE AUX ADVERSAIRES

                if (enemyRoles.isNotEmpty()) {
                    val differentRole = enemyRoles.none {
                        it == role
                    }

                    if (differentRole) {
                        add(2, "Diversifie les rôles de l'équipe")
                    }
                }

                // SCORE STRATEGIQUE

                val safeStrategicScore =
                    strategicScore.coerceIn(0, 100)

                // STATISTIQUES REELLES BRAWLPRO

                val stats = statsByBrawler[normalize(candidate.name)]

                val finalScore = if (
                    stats != null &&
                    stats.picks > 0
                ) {

                    val winRate = stats.winRate.coerceIn(0.0, 100.0)
                    val starRate = stats.starPlayerRate.coerceIn(0.0, 100.0)

                    // Le taux de victoire est prioritaire.
                    val performanceScore =
                        (winRate * 0.75) + (starRate * 0.25)

                    // Plus il y a de sélections, plus les données pèsent.
                    val confidence =
                        stats.picks.toDouble() /
                            (stats.picks.toDouble() + 5000.0)

                    val statsWeight = 0.65 * confidence

                    reasons.add(
                        "BrawlPro : victoires ${"%.1f".format(Locale.FRANCE, winRate)} %"
                    )
                    reasons.add(
                        "Joueur vedette : ${"%.1f".format(Locale.FRANCE, starRate)} %"
                    )
                    reasons.add(
                        "Sélections : ${stats.picks}"
                    )

                    (
                        safeStrategicScore * (1.0 - statsWeight) +
                            performanceScore * statsWeight
                    ).toInt().coerceIn(0, 100)

                } else {
                    reasons.add("Classement basé sur l'analyse stratégique")
                    safeStrategicScore
                }

                if (mapName.isNotBlank()) {
                    reasons.add("Carte détectée : $mapName")
                } else {
                    reasons.add("Analyse basée sur le mode de jeu")
                }

                CoachRecommendation(
                    brawler = candidate,
                    score = finalScore,
                    reasons = reasons.distinct()
                )
            }
            .sortedWith(
                compareByDescending<CoachRecommendation> {
                    it.score
                }.thenBy {
                    it.brawler.name
                }
            )
            .take(limit)
    }
}
