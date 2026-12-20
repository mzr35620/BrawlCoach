
package com.example.brawlcoach

import java.text.Normalizer
import java.util.Locale

data class CoachRecommendation(
    val brawler: Brawler,
    val score: Int,
    val reasons: List<String>
)

object BrawlCoachAI {

    private data class MapStatsSnapshot(
        val mapName: String,
        val stats: List<BrawlProBrawlerStat>
    )

    @Volatile
    private var currentSnapshot = MapStatsSnapshot(
        mapName = "",
        stats = emptyList()
    )

    fun setMapStats(
        mapName: String,
        stats: List<BrawlProBrawlerStat>
    ) {
        currentSnapshot = MapStatsSnapshot(
            mapName = normalize(mapName),
            stats = stats.toList()
        )
    }

    fun clearMapStats() {
        currentSnapshot = MapStatsSnapshot(
            mapName = "",
            stats = emptyList()
        )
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

    fun recommend(
        brawlers: List<Brawler>,
        modeName: String,
        mapName: String,
        allies: List<String>,
        enemies: List<String>,
        limit: Int = 3
    ): List<CoachRecommendation> {

        if (
            brawlers.isEmpty() ||
            mapName.isBlank() ||
            limit <= 0
        ) {
            return emptyList()
        }

        // Les alliés, adversaires et le mode ne modifient
        // pas artificiellement les statistiques de la carte.

        val snapshot = currentSnapshot

        if (normalize(mapName) != snapshot.mapName) {
            return emptyList()
        }

        val validStats = snapshot.stats.filter { stat ->
            stat.name.isNotBlank() &&
            stat.picks > 0 &&
            stat.winRate in 0.0..100.0 &&
            stat.starPlayerRate in 0.0..100.0
        }

        if (validStats.isEmpty()) {
            return emptyList()
        }

        // En cas de doublon, conserver l'entrée
        // ayant le plus grand nombre de sélections.
        val statsByBrawler = validStats
            .groupBy { normalize(it.name) }
            .mapValues { (_, entries) ->
                entries.maxByOrNull { it.picks }!!
            }

        val recommendations = brawlers.mapNotNull { candidate ->

            val stats = statsByBrawler[normalize(candidate.name)]
                ?: return@mapNotNull null

            val winRate = stats.winRate
            val starRate = stats.starPlayerRate

            // Performance basée sur les données BrawlPro.
            val performance =
                (winRate * 0.80) +
                (starRate * 0.20)

            // Réduction de l'influence des petits échantillons.
            val confidence =
                stats.picks.toDouble() /
                (stats.picks.toDouble() + 500.0)

            // Score ramené vers 50 lorsque les données
            // sont encore insuffisantes.
            val reliablePerformance =
                50.0 + ((performance - 50.0) * confidence)

            val score = reliablePerformance
                .toInt()
                .coerceIn(0, 100)

            val reasons = listOf(
                "Victoires sur cette carte : ${
                    "%.1f".format(Locale.FRANCE, winRate)
                } %",
                "Joueur vedette : ${
                    "%.1f".format(Locale.FRANCE, starRate)
                } %",
                "Sélections : ${stats.picks}",
                "Statistiques réelles BrawlPro"
            )

            CoachRecommendation(
                brawler = candidate,
                score = score,
                reasons = reasons
            )
        }

        return recommendations
            .sortedWith(
                compareByDescending<CoachRecommendation> { it.score }
                    .thenByDescending {
                        statsByBrawler[normalize(it.brawler.name)]?.picks ?: 0
                    }
                    .thenBy { it.brawler.name }
            )
            .take(limit)
    }
}
