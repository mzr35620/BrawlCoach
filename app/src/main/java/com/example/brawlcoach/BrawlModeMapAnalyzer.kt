
package com.example.brawlcoach

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.Text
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
            "razzia de gemmes", "razzia de gemme",
            "razzia gemmes", "gem grab", "gemgrab"
        ),
        "brawl ball" to listOf(
            "brawlball", "brawl ball", "balle brawl"
        ),
        "showdown" to listOf(
            "survivant solo", "survivant duo",
            "solo showdown", "duo showdown", "showdown"
        ),
        "knockout" to listOf(
            "hors jeu", "hors-jeu", "knockout"
        ),
        "bounty" to listOf("prime", "bounty"),
        "heist" to listOf("braquage", "heist"),
        "hot zone" to listOf(
            "zone reservee", "hot zone", "hotzone"
        ),
        "wipeout" to listOf("chasse ouverte", "wipeout"),
        "duels" to listOf("duels", "duel"),
        "basket brawl" to listOf(
            "basket brawl", "basketbrawl", "basket"
        ),
        "volley brawl" to listOf(
            "volley brawl", "volleybrawl", "volley"
        ),
        "brawl hockey" to listOf(
            "brawl hockey", "hockey brawl", "brawlhockey"
        ),
        "payload" to listOf("cargaison", "payload"),
        "big game" to listOf("big game", "biggame", "gros jeu"),
        "boss fight" to listOf(
            "boss fight", "combat de boss", "bossfight"
        ),
        "robo rumble" to listOf(
            "robo rumble", "robots a gogo", "roborumble"
        ),
        "siege" to listOf("siege", "siège"),
        "takedown" to listOf("takedown", "demolition"),
        "lone star" to listOf("lone star", "etoile solitaire"),
        "hunters" to listOf("hunters", "chasseurs"),
        "present plunder" to listOf(
            "present plunder", "vol de cadeaux"
        ),
        "trophy thieves" to listOf(
            "trophy thieves", "vol de trophees"
        ),
        "hold the trophy" to listOf(
            "hold the trophy", "tenir le trophee"
        ),
        "last stand" to listOf("last stand", "dernier combat"),
        "trophy escape" to listOf(
            "trophy escape", "fuite de trophees"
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

    private fun levenshtein(first: String, second: String): Int {
        if (first == second) return 0
        if (first.isEmpty()) return second.length
        if (second.isEmpty()) return first.length

        var previous = IntArray(second.length + 1) { it }

        for (i in first.indices) {
            val current = IntArray(second.length + 1)
            current[0] = i + 1

            for (j in second.indices) {
                val cost = if (first[i] == second[j]) 0 else 1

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

    private fun similarity(first: String, second: String): Double {
        if (first.isBlank() || second.isBlank()) return 0.0

        val a = compact(first)
        val b = compact(second)

        if (a == b) return 1.0

        val longest = max(a.length, b.length)
        if (longest == 0) return 0.0

        return 1.0 - levenshtein(a, b).toDouble() / longest
    }

    private fun phraseScore(text: String, phrase: String): Double {
        val normalizedText = normalize(text)
        val normalizedPhrase = normalize(phrase)

        if (normalizedText.isBlank() || normalizedPhrase.isBlank()) {
            return 0.0
        }

        if (" $normalizedText ".contains(" $normalizedPhrase ")) {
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
            best = max(best, similarity(lines[i], phrase))

            if (i + 1 < lines.size) {
                best = max(
                    best,
                    similarity("${lines[i]} ${lines[i + 1]}", phrase)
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

    private fun aliasesFor(mode: BrawlGameMode): List<String> {
        val candidates = listOf(
            mode.name,
            mode.scHash,
            mode.tid
        )

        val result = mutableListOf<String>()

        for ((canonical, aliases) in modeAliases) {
            val canonicalCompact = compact(canonical)

            val matches = candidates.any { candidate ->
                val candidateCompact = compact(candidate)

                candidateCompact == canonicalCompact ||
                    candidateCompact.contains(canonicalCompact) ||
                    (
                        canonicalCompact.contains(candidateCompact) &&
                            candidateCompact.length >= 5
                    )
            }

            if (matches) {
                result.add(canonical)
                result.addAll(aliases)
            }
        }

        return result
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
            .maxOfOrNull { phraseScore(text, it) } ?: 0.0
    }

    // Refuse de choisir au hasard si plusieurs modes
    // sont présents avec des scores similaires.
    private fun detectMode(
        text: String,
        modes: List<BrawlGameMode>
    ): BrawlGameMode? {

        if (text.isBlank() || modes.isEmpty()) return null

        val scoredModes = modes
            .filter { !it.disabled && it.name.isNotBlank() }
            .map { mode ->
                mode to modeScore(text, mode)
            }
            .filter { it.second >= 0.78 }
            .groupBy { normalize(it.first.name) }
            .mapNotNull { (_, entries) ->
                entries.maxByOrNull { it.second }
            }
            .sortedByDescending { it.second }

        if (scoredModes.isEmpty()) return null

        val best = scoredModes.first()

        if (scoredModes.size > 1) {
            val second = scoredModes[1]

            // Deux modes presque aussi probables :
            // l'écran est considéré comme ambigu.
            if (second.second >= best.second - 0.12) {
                return null
            }
        }

        return best.first
    }

    private fun detectMap(
        text: String,
        maps: List<BrawlMap>,
        modeId: Int
    ): BrawlMap? {

        if (modeId <= 0 || text.isBlank()) return null

        val compatibleMaps = maps.filter {
            it.gameModeId == modeId &&
                it.name.isNotBlank() &&
                !it.disabled
        }

        if (compatibleMaps.isEmpty()) return null

        return compatibleMaps
            .map { map ->
                map to phraseScore(text, map.name)
            }
            .filter { it.second >= 0.82 }
            .maxByOrNull { it.second }
            ?.first
    }

    fun analyze(
        bitmap: Bitmap,
        onResult: (Result<BrawlModeMapDetection>) -> Unit
    ) {

        if (bitmap.isRecycled) {
            onResult(
                Result.failure(
                    IllegalArgumentException("Image indisponible.")
                )
            )
            return
        }

        val image = InputImage.fromBitmap(bitmap, 0)

        recognizer.process(image)
            .addOnSuccessListener { visionText: Text ->

                val rawText = visionText.text

                val modes = BrawlModeMapStore.modes
                val maps = BrawlModeMapStore.maps

                val detectedMode = detectMode(rawText, modes)

                val detectedMap = detectedMode?.let { mode ->
                    detectMap(rawText, maps, mode.id)
                }

                val detection = BrawlModeMapDetection(
                    modeName = detectedMode?.name,
                    mapName = detectedMap?.name,
                    detectedText = normalize(rawText)
                )

                BrawlModeMapStore.updateDetection(detection)

                onResult(Result.success(detection))
            }
            .addOnFailureListener { error ->
                onResult(Result.failure(error))
            }
    }

    fun close() {
        recognizer.close()
    }
}
