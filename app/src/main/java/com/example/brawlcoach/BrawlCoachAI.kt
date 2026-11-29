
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
        GEM_GRAB,
        SHOWDOWN,
        BRAWL_BALL,
        BASKET,
        VOLLEY,
        HOCKEY,
        HEIST,
        HOT_ZONE,
        KNOCKOUT,
        BOUNTY,
        WIPEOUT,
        DUELS,
        PAYLOAD,
        BIG_GAME,
        BOSS_FIGHT,
        ROBO_RUMBLE,
        SIEGE,
        LONE_STAR,
        TAKEDOWN,
        HUNTERS,
        PRESENT_PLUNDER,
        TROPHY_THIEVES,
        HOLD_THE_TROPHY,
        LAST_STAND,
        UNKNOWN
    }

    private fun normalize(value: String): String {
        return Normalizer.normalize(
            value.lowercase(Locale.ROOT),
            Normalizer.Form.NFD
        )
            .replace(Regex("\\p{Mn}+"), "")
            .replace("-", " ")
            .replace("_", " ")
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
            mode == "duo" ||
            mode.contains("solo showdown") ||
            mode.contains("duo showdown") -> ModeType.SHOWDOWN

            mode.contains("brawl ball") ||
            mode.contains("foot") -> ModeType.BRAWL_BALL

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
        val normalizedMap = normalize(mapName)

        val allyNames = allies.filter { it.isNotBlank() }
        val enemyNames = enemies.filter { it.isNotBlank() }

        val allyClasses = allyNames.mapNotNull { name ->
            brawlers.find {
                it.name.equals(name, true)
            }?.className
        }

        val enemyClasses = enemyNames.mapNotNull { name ->
            brawlers.find {
                it.name.equals(name, true)
            }?.className
        }

        return brawlers
            .filter { candidate ->
                allyNames.none {
                    it.equals(candidate.name, true)
                } && enemyNames.none {
                    it.equals(candidate.name, true)
                }
            }
            .map { candidate ->

                var score = 50
                val reasons = mutableListOf<String>()

                val role = normalize(candidate.className)

                val abilities = (
                    candidate.gadgets + candidate.starPowers
                ).joinToString(" ") {
                    "${it.name} ${it.description}"
                }.let { normalize(it) }

                fun addScore(points: Int, reason: String) {
                    score += points
                    reasons.add(reason)
                }

                val isTank = role.contains("tank")
                val isAssassin = role.contains("assassin")
                val isSupport = role.contains("support")
                val isController = role.contains("controller")
                val isMarksman = role.contains("marksman")
                val isDamage = role.contains("damage")
                val isArtillery = role.contains("artillery")

                val hasHealing =
                    abilities.contains("heal") ||
                    abilities.contains("healing") ||
                    abilities.contains("soin") ||
                    abilities.contains("soigne")

                val hasShield =
                    abilities.contains("shield") ||
                    abilities.contains("bouclier")

                val hasMobility =
                    abilities.contains("dash") ||
                    abilities.contains("teleport") ||
                    abilities.contains("teleportation") ||
                    abilities.contains("charge")

                val hasControl =
                    abilities.contains("slow") ||
                    abilities.contains("ralent") ||
                    abilities.contains("stun") ||
                    abilities.contains("etour") ||
                    abilities.contains("immobil")

                // STRATEGIE PAR MODE

                when (mode) {

                    ModeType.GEM_GRAB -> {
                        if (isController) addScore(13, "Contrôle du centre")
                        if (isSupport) addScore(10, "Protection des porteurs de gemmes")
                        if (isMarksman) addScore(8, "Pression à distance")
                    }

                    ModeType.SHOWDOWN -> {
                        if (isTank || isAssassin) addScore(11, "Efficace en combat rapproché")
                        if (isDamage) addScore(8, "Bonne capacité de combat")
                        if (hasHealing || hasShield) addScore(6, "Meilleure survie")
                        if (hasMobility) addScore(4, "Mobilité utile pour se repositionner")
                    }

                    ModeType.BRAWL_BALL,
                    ModeType.PRESENT_PLUNDER,
                    ModeType.TROPHY_THIEVES -> {
                        if (isTank) addScore(13, "Résistance pour avancer vers l'objectif")
                        if (isAssassin) addScore(10, "Mobilité pour attaquer rapidement")
                        if (isController) addScore(9, "Contrôle des accès à l'objectif")
                        if (hasMobility) addScore(4, "Mobilité offensive")
                    }

                    ModeType.BASKET -> {
                        if (isTank) addScore(12, "Résistance près du panier")
                        if (isAssassin) addScore(10, "Mobilité offensive")
                        if (isController) addScore(9, "Contrôle de la zone du panier")
                    }

                    ModeType.VOLLEY,
                    ModeType.HOCKEY -> {
                        if (isController) addScore(12, "Contrôle de la zone de jeu")
                        if (isMarksman || isArtillery) addScore(10, "Pression à distance")
                        if (isSupport) addScore(8, "Soutien de l'équipe")
                    }

                    ModeType.HEIST,
                    ModeType.TAKEDOWN -> {
                        if (isDamage) addScore(14, "Potentiel de dégâts important sur l'objectif")
                        if (isTank) addScore(9, "Peut avancer sous la pression")
                        if (isAssassin) addScore(8, "Attaque rapide")
                    }

                    ModeType.HOT_ZONE,
                    ModeType.HOLD_THE_TROPHY -> {
                        if (isController) addScore(14, "Contrôle de la zone")
                        if (isTank) addScore(11, "Peut tenir la position")
                        if (isSupport) addScore(9, "Soutien des alliés")
                    }

                    ModeType.KNOCKOUT,
                    ModeType.BOUNTY,
                    ModeType.WIPEOUT,
                    ModeType.LONE_STAR -> {
                        if (isMarksman) addScore(13, "Efficace à distance")
                        if (isArtillery) addScore(10, "Pression à longue portée")
                        if (isController) addScore(9, "Contrôle des déplacements adverses")
                    }

                    ModeType.DUELS -> {
                        if (isAssassin) addScore(11, "Potentiel en duel individuel")
                        if (isDamage) addScore(10, "Capacité à éliminer rapidement")
                        if (isTank) addScore(8, "Résistance en combat")
                    }

                    ModeType.PAYLOAD,
                    ModeType.SIEGE -> {
                        if (isTank) addScore(12, "Résistance pour accompagner l'objectif")
                        if (isController) addScore(11, "Contrôle du parcours")
                        if (isDamage) addScore(9, "Pression offensive")
                    }

                    ModeType.BIG_GAME,
                    ModeType.BOSS_FIGHT,
                    ModeType.ROBO_RUMBLE,
                    ModeType.LAST_STAND -> {
                        if (isDamage) addScore(13, "Potentiel de dégâts important")
                        if (isSupport) addScore(10, "Soutien et maintien de l'équipe")
                        if (isTank) addScore(9, "Bonne résistance")
                    }

                    ModeType.HUNTERS -> {
                        if (isAssassin) addScore(12, "Mobilité pour chasser les adversaires")
                        if (isDamage) addScore(10, "Capacité d'élimination")
                        if (isMarksman) addScore(8, "Pression à distance")
                    }

                    ModeType.UNKNOWN -> {
                        if (isController) addScore(8, "Profil polyvalent et contrôle")
                        if (isDamage) addScore(8, "Bon potentiel offensif")
                        if (isMarksman) addScore(7, "Pression à distance")
                        if (isTank) addScore(6, "Résistance")
                        if (isSupport) addScore(6, "Soutien de l'équipe")
                        if (isAssassin) addScore(6, "Mobilité offensive")
                        if (isArtillery) addScore(6, "Pression de zone")
                    }
                }

                // CAPACITES

                if (hasHealing) {
                    addScore(5, "Dispose d'une capacité de soin")
                }

                if (hasShield) {
                    addScore(4, "Dispose d'une capacité défensive")
                }

                if (hasControl) {
                    addScore(4, "Dispose d'une capacité de contrôle")
                }

                if (hasMobility) {
                    addScore(3, "Dispose d'une capacité de mobilité")
                }

                // COMPLEMENTARITE DE L'EQUIPE

                if (allyClasses.isNotEmpty()) {
                    val sameRole = allyClasses.count {
                        normalize(it) == role
                    }

                    if (sameRole == 0) {
                        addScore(5, "Complète les rôles de l'équipe")
                    } else if (sameRole >= 2) {
                        score -= 5
                        reasons.add("Rôle déjà présent chez les alliés")
                    }
                }

                // COMPARAISON AVEC LES ADVERSAIRES

                val enemyRoleCount = enemyClasses.count {
                    normalize(it) == role
                }

                if (enemyRoleCount > 0) {
                    score -= enemyRoleCount * 2
                    reasons.add("Diversifie les rôles face aux adversaires")
                }

                // CARTE : elle est conservée pour les prochaines
                // règles spécifiques lorsqu'une donnée de carte fiable
                // sera disponible dans le catalogue.

                if (normalizedMap.isNotBlank()) {
                    reasons.add("Carte prise en compte : $mapName")
                } else {
                    reasons.add("Recommandation basée sur le mode de jeu")
                }

                if (reasons.isEmpty()) {
                    reasons.add("Profil général à comparer")
                }

                CoachRecommendation(
                    brawler = candidate,
                    score = score.coerceIn(0, 100),
                    reasons = reasons.distinct()
                )
            }
            .sortedByDescending { it.score }
            .take(limit)
    }
}
