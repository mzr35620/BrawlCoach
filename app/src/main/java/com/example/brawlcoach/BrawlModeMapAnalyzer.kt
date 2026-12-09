
package com.example.brawlcoach

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max

object BrawlModeMapAnalyzer {

    private val recognizer = TextRecognition.getClient(
        TextRecognizerOptions.DEFAULT_OPTIONS
    )

    private val modeAliases = mapOf(
        "gem grab" to listOf(
            "razzia de gemmes",
            "razzia de gemme",
            "razzia gemmes",
            "gem grab",
            "gemgrab"
        ),
        "brawl ball" to listOf(
            "brawlball",
            "brawl ball",
            "balle brawl"
        ),
        "showdown" to listOf(
            "survivant solo",
            "survivant duo",
            "solo showdown",
            "duo showdown",
            "showdown"
        ),
        "knockout" to listOf(
            "knockout",
            "hors jeu",
            "hors-jeu"
        ),
        "bounty" to listOf(
            "prime",
            "bounty"
        ),
        "heist" to listOf(
            "braquage",
            "heist"
        ),
        "hot zone" to listOf(
            "zone reservee",
            "hot zone",
            "hotzone"
        ),
        "wipeout" to listOf(
            "chasse ouverte",
            "wipeout"
        ),
        "duels" to listOf(
            "duels",
            "duel"
        ),
        "basket brawl" to listOf(
            "basket brawl",
            "basketbrawl",
            "basket"
        ),
        "volley brawl" to listOf(
            "volley brawl",
            "volleybrawl",
            "volley"
        ),
        "brawl hockey" to listOf(
            "brawl hockey",
            "hockey brawl",
            "brawlhockey"
        ),
        "payload" to listOf(
            "cargaison",
            "payload"
        ),
        "big game" to listOf(
            "big game",
            "biggame",
            "gros jeu"
        ),
        "boss fight" to listOf(
            "boss fight",
            "combat de boss",
            "bossfight"
        ),
        "robo rumble" to listOf(
            "robo rumble",
            "robots a gogo",
            "roborumble"
        ),
        "siege" to listOf(
            "siege",
            "siège"
        ),
        "takedown" to listOf(
            "takedown",
            "demolition"
        ),
        "lone star" to listOf(
            "lone star",
            "etoile solitaire"
        ),
        "hunters" to listOf(
            "hunters",
            "chasseurs"
        ),
        "present plunder" to listOf(
            "present plunder",
            "vol de cadeaux"
        ),
        "trophy thieves" to listOf(
            "trophy thieves",
            "vol de trophees"
        ),
        "hold the trophy" to listOf(
            "hold the trophy",
            "tenir le trophee"
        ),
        "last stand" to listOf(
            "last stand",
            "dernier combat"
        ),
        "trophy escape" to listOf(
            "trophy escape",
            "fuite de trophees"
        )
    )

    private val mapAliases = mapOf(
        "gem fort" to listOf(
            "gem fort",
            "fort de gemmes",
            "fort des gemmes"
        ),
        "dungeon train" to listOf(
            "train donjon",
            "dungeon train"
        ),
        "pincer movement" to listOf(
            "pincer movement",
            "prise en tenaille"
        )
    )

    private fun normalize(value: String): String {
        val separated = value.replace(
            Regex("([a-z])([A-Z])"),
            "$1 $2"
        )

        return Normalizer.normalize(
            separated.lowercase(Locale.ROOT),
            Normalizer.Form.NFD
        )
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    private fun compact(value: String): String {
        return normalize(value).replace(" ", "")
    }

    private fun isHomeScreen(text: String): Boolean {
        val normalizedText = " ${normalize(text)} "

        val gameMarkers = listOf(
            "hors jeu",
            "prise en tenaille",
            "brawl ball",
            "razzia de gemmes",
            "survivant solo",
            "survivant duo",
            "braquage",
            "zone reservee",
            "duels"
        )

        if (gameMarkers.any { marker ->
                phraseScore(text, marker) >= 0.90
            }
        ) {
            return false
        }

        val homeMarkers = listOf(
            "brawlers",
            "magasin",
            "amis",
            "club",
            "quetes",
            "buffies",
            "brawledays",
            "infos",
            "nouve",
            "jouer"
        )

        val detectedMarkers = homeMarkers.count { marker ->
            normalizedText.contains(" $marker ")
        }

        return detectedMarkers >= 3
    }

    private fun mapScore(
        text: String,
        map: BrawlMap
    ): Double {
        val candidates = mutableListOf<String>()

        candidates.add(map.name)
        candidates.add(map.hash)

        for ((canonical, aliases) in mapAliases) {
            val knownNames = listOf(canonical) + aliases

            val matches = listOf(
                map.name,
                map.hash
            )
                .filter { it.isNotBlank() }
                .any { apiName ->
                    knownNames.any { knownName ->
                        compact(apiName) == compact(knownName)
                    }
                }

            if (matches) {
                candidates.add(canonical)
                candidates.addAll(aliases)
            }
        }

        return candidates
            .filter { it.isNotBlank() }
            .maxOfOrNull {
                phraseScore(text, it)
            } ?: 0.0
    }

    private fun levenshtein(
        first: String,
        second: String
    ): Int {
        if (first == second) return 0
        if (first.isEmpty()) return second.length
        if (second.isEmpty()) return first.length

        var previous = IntArray(second.length + 1) { it }

        for (i in first.indices) {
            val current = IntArray(second.length + 1)
            current[0] = i + 1

            for (j in second.indices) {
                val cost =
                    if (first[i] == second[j]) 0 else 1

                current[j + 1] = minOf(
                    current[j] + 1,
                    previous[j + 1] + 1,
                    previous[j] + cost
                )
            }

            previous = current
        }

        return previous[second.length]
    }

    private fun similarity(
        first: String,
        second: String
    ): Double {
        if (first.isBlank() || second.isBlank()) return 0.0

        val a = compact(first)
        val b = compact(second)

        if (a == b) return 1.0

        val longest = max(a.length, b.length)

        if (longest == 0) return 0.0

        return 1.0 -
            levenshtein(a, b).toDouble() / longest
    }

    private fun phraseScore(
        text: String,
        phrase: String
    ): Double {
        val normalizedText = normalize(text)
        val normalizedPhrase = normalize(phrase)

        if (
            normalizedText.isBlank() ||
            normalizedPhrase.isBlank()
        ) {
            return 0.0
        }

        if (
            " $normalizedText ".contains(
                " $normalizedPhrase "
            )
        ) {
            return 1.0
        }

        val compactText = compact(normalizedText)
        val compactPhrase = compact(normalizedPhrase)

        if (
            compactPhrase.length >= 5 &&
            compactText.contains(compactPhrase)
        ) {
            return 0.99
        }

        val lines = text.lines()
            .map { normalize(it) }
            .filter { it.isNotBlank() }

        var best = 0.0

        for (i in lines.indices) {
            best = max(
                best,
                similarity(lines[i], phrase)
            )

            if (i + 1 < lines.size) {
                best = max(
                    best,
                    similarity(
                        "${lines[i]} ${lines[i + 1]}",
                        phrase
                    )
                )
            }

            if (i + 2 < lines.size) {
                best = max(
                    best,
                    similarity(
                        "${lines[i]} ${lines[i + 1]} ${lines[i + 2]}",
                        phrase
                    )
                )
            }
        }

        val threshold = when {
            compactPhrase.length >= 12 -> 0.78
            compactPhrase.length >= 8 -> 0.84
            else -> 0.92
        }

        return if (best >= threshold) best else 0.0
    }

    private fun aliasesFor(
        mode: BrawlGameMode
    ): List<String> {
        val candidates = listOf(
            mode.name,
            mode.scHash,
            mode.tid
        ).filter { it.isNotBlank() }

        val result = mutableListOf<String>()

        for ((canonical, aliases) in modeAliases) {
            val knownNames = listOf(canonical) + aliases

            val matches = candidates.any { candidate ->
                knownNames.any { knownName ->
                    compact(candidate) == compact(knownName) ||
                        (
                            compact(candidate).length >= 5 &&
                            compact(candidate).contains(
                                compact(knownName)
                            )
                        )
                }
            }

            if (matches) {
                result.add(canonical)
                result.addAll(aliases)
            }
        }

        return result.distinct()
    }

    private fun modeScore(
        text: String,
        mode: BrawlGameMode
    ): Double {
        val candidates = mutableListOf<String>()

        candidates.add(mode.name)
        candidates.add(mode.scHash)
        candidates.add(mode.tid)
        candidates.addAll(aliasesFor(mode))

        return candidates
            .filter { it.isNotBlank() }
            .maxOfOrNull {
                phraseScore(text, it)
            } ?: 0.0
    }

    private fun detectModeFromMap(
        text: String
    ): BrawlGameMode? {
        val modes = BrawlModeMapStore.modes
            .filter { !it.disabled }

        val maps = BrawlModeMapStore.maps
            .filter { !it.disabled }

        var bestMode: BrawlGameMode? = null
        var bestScore = 0.0

        for (map in maps) {
            val score = mapScore(text, map)

            if (score < 0.82) continue

            val associatedMode = modes.firstOrNull {
                it.id == map.gameModeId
            } ?: continue

            if (score > bestScore) {
                bestScore = score
                bestMode = associatedMode
            }
        }

        return bestMode
    }

    private fun detectMode(
        text: String
    ): BrawlGameMode? {
        val modes = BrawlModeMapStore.modes
            .filter { !it.disabled }

        if (modes.isEmpty()) return null

        val modeFromMap = detectModeFromMap(text)

        if (modeFromMap != null) {
            return modeFromMap
        }

        val scoredModes = modes.map { mode ->
            mode to modeScore(text, mode)
        }.sortedByDescending { it.second }

        val best = scoredModes.firstOrNull()
            ?: return null

        val secondScore =
            scoredModes.getOrNull(1)?.second ?: 0.0

        if (best.second < 0.78) return null

        if (
            secondScore > 0.0 &&
            best.second - secondScore < 0.12
        ) {
            return null
        }

        return best.first
    }

    private fun detectMap(
        text: String,
        mode: BrawlGameMode?
    ): BrawlMap? {
        if (mode == null) return null

        val maps = BrawlModeMapStore.maps
            .filter {
                !it.disabled &&
                    it.gameModeId == mode.id
            }

        if (maps.isEmpty()) return null

        return maps
            .map { map ->
                map to mapScore(text, map)
            }
            .filter { it.second >= 0.82 }
            .maxByOrNull { it.second }
            ?.first
    }

    private fun keepPreviousDetection(
        detectedText: String
    ): BrawlModeMapDetection? {
        val previous =
            BrawlModeMapStore.latestDetection
                ?: return null

        if (previous.modeName.isNullOrBlank()) {
            return null
        }

        return BrawlModeMapDetection(
            modeName = previous.modeName,
            mapName = previous.mapName,
            detectedText = detectedText.ifBlank {
                previous.detectedText
            }
        )
    }

    fun analyze(
        bitmap: Bitmap,
        onResult: (BrawlModeMapDetection) -> Unit
    ) {
        val image = InputImage.fromBitmap(bitmap, 0)

        recognizer.process(image)
            .addOnSuccessListener { visionText ->

                val detectedText = visionText.text

                if (isHomeScreen(detectedText)) {

                    val detection = BrawlModeMapDetection(
                        modeName = null,
                        mapName = null,
                        detectedText = detectedText
                    )

                    BrawlModeMapStore.updateDetection(detection)
                    onResult(detection)

                    return@addOnSuccessListener
                }

                val detectedMode = detectMode(detectedText)

                val detectedMap = detectMap(
                    detectedText,
                    detectedMode
                )

                val previous =
                    BrawlModeMapStore.latestDetection

                val detection =
                    if (detectedMode != null) {

                        val previousMap =
                            previous?.mapName?.takeIf {
                                previous.modeName == detectedMode.name
                            }

                        BrawlModeMapDetection(
                            modeName = detectedMode.name,
                            mapName = detectedMap?.name ?: previousMap,
                            detectedText = detectedText
                        )

                    } else {

                        keepPreviousDetection(detectedText)
                            ?: BrawlModeMapDetection(
                                modeName = null,
                                mapName = null,
                                detectedText = detectedText
                            )
                    }

                BrawlModeMapStore.updateDetection(detection)
                onResult(detection)
            }
            .addOnFailureListener { error ->

                val previous = keepPreviousDetection(
                    "Erreur OCR : ${
                        error.message ?: "erreur inconnue"
                    }"
                )

                val detection = previous
                    ?: BrawlModeMapDetection(
                        modeName = null,
                        mapName = null,
                        detectedText = "Erreur OCR : ${
                            error.message ?: "erreur inconnue"
                        }"
                    )

                BrawlModeMapStore.updateDetection(detection)
                onResult(detection)
            }
    }
}
