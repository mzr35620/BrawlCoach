
package com.example.brawlcoach

import org.jsoup.Jsoup
import java.util.Locale

data class BrawlProBrawlerStat(
    val name: String,
    val winRate: Double,
    val starPlayerRate: Double,
    val picks: Int
)

object BrawlProStats {

    fun fetchMapStats(mapSlug: String): List<BrawlProBrawlerStat> {

        require(mapSlug.matches(Regex("[A-Za-z0-9-]+"))) {
            "Nom de carte invalide"
        }

        val url = "https://brawlpro.app/maps/${mapSlug.lowercase(Locale.ROOT)}/"

        val document = Jsoup.connect(url)
            .userAgent("Mozilla/5.0")
            .timeout(15000)
            .get()

        val table = document.select("table").firstOrNull()
            ?: return emptyList()

        return table.select("tr").mapNotNull { row ->

            val cells = row.select("th, td")

            if (cells.size < 4) {
                return@mapNotNull null
            }

            val name = cells[0].text()
                .replace(Regex("^\\d+\\s*"), "")
                .trim()

            val winRate = cells[1].text()
                .replace("%", "")
                .replace(",", ".")
                .toDoubleOrNull()

            val starRate = cells[2].text()
                .replace("%", "")
                .replace(",", ".")
                .toDoubleOrNull()

            val picks = cells[3].text()
                .replace(",", "")
                .replace(" ", "")
                .toIntOrNull()

            if (
                name.isBlank() ||
                winRate == null ||
                starRate == null ||
                picks == null
            ) {
                null
            } else {
                BrawlProBrawlerStat(
                    name = name,
                    winRate = winRate,
                    starPlayerRate = starRate,
                    picks = picks
                )
            }
        }
    }
}
