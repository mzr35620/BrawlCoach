
package com.example.brawlcoach

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class BrawlAbility(
    val id: Int,
    val name: String,
    val imageUrl: String,
    val description: String
)

data class Brawler(
    val id: Int,
    val name: String,
    val imageUrl: String,
    val rarity: String,
    val className: String,
    val gadgets: List<BrawlAbility>,
    val starPowers: List<BrawlAbility>
)

data class BrawlMap(
    val id: Int,
    val name: String,
    val imageUrl: String,
    val gameMode: String,
    val disabled: Boolean,
    val gameModeId: Int = 0,
    val hash: String = "",
    val frenchName: String = ""
)

data class BrawlGameMode(
    val id: Int,
    val name: String,
    val imageUrl: String,
    val disabled: Boolean,
    val scHash: String = "",
    val tid: String = ""
)

object BrawlApi {

    private const val BASE_URL = "https://api.brawlapi.com"

    private const val CACHE_FILE = "brawl_api_cache"
    private const val MAPS_KEY = "maps_json"
    private const val MAPS_TIME_KEY = "maps_time"
    private const val FRENCH_MAPS_KEY = "french_maps_json"
    private const val FRENCH_TIME_KEY = "french_maps_time"

    private const val CACHE_DURATION = 6 * 60 * 60 * 1000L

    @Volatile
    private var memoryMaps: List<BrawlMap> = emptyList()

    @Volatile
    private var memoryMapsTime = 0L

    private fun downloadText(path: String): String {
        val connection = URL("$BASE_URL$path")
            .openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "application/json")

            if (connection.responseCode != 200) {
                throw Exception("Erreur API : ${connection.responseCode}")
            }

            return connection.inputStream
                .bufferedReader()
                .use { it.readText() }

        } finally {
            connection.disconnect()
        }
    }

    private fun download(path: String): JSONObject {
        return JSONObject(downloadText(path))
    }

    private fun parseMaps(jsonText: String): List<BrawlMap> {
        val array = JSONObject(jsonText)
            .optJSONArray("list")
            ?: return emptyList()

        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index)
                ?: return@mapNotNull null

            val mode = item.optJSONObject("gameMode")
            val id = item.optInt("id")
            val name = item.optString("name", "")

            if (id == 0 || name.isBlank()) {
                return@mapNotNull null
            }

            BrawlMap(
                id = id,
                name = name,
                imageUrl = item.optString("imageUrl", ""),
                gameMode = mode?.optString("name", "") ?: "",
                disabled = item.optBoolean("disabled", false),
                gameModeId = mode?.optInt("id", 0) ?: 0,
                hash = item.optString("hash", "")
            )
        }.distinctBy { it.id }
    }

    private fun readAbilities(
        json: JSONObject,
        key: String
    ): List<BrawlAbility> {
        val array = json.optJSONArray(key)
            ?: return emptyList()

        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index)
                ?: return@mapNotNull null

            if (!item.optBoolean("released", true)) {
                return@mapNotNull null
            }

            BrawlAbility(
                id = item.optInt("id"),
                name = item.optString("name"),
                imageUrl = item.optString("imageUrl"),
                description = item.optString("description")
            )
        }
    }

    // Récupération de tous les Brawlers présents dans l'API.
    fun getBrawlers(): List<Brawler> {
        val array = download("/v1/brawlers")
            .optJSONArray("list")
            ?: return emptyList()

        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index)
                ?: return@mapNotNull null

            val id = item.optInt("id")
            val name = item.optString("name", "").trim()

            if (id <= 0 || name.isBlank()) {
                return@mapNotNull null
            }

            val rarity = item.optJSONObject("rarity")
            val brawlerClass = item.optJSONObject("class")

            val imageUrl = item.optString("imageUrl2", "")
                .ifBlank {
                    item.optString("imageUrl", "")
                }

            Brawler(
                id = id,
                name = name,
                imageUrl = imageUrl,
                rarity = rarity?.optString("name") ?: "",
                className = brawlerClass?.optString("name") ?: "",
                gadgets = readAbilities(item, "gadgets"),
                starPowers = readAbilities(item, "starPowers")
            )
        }.distinctBy { it.id }
    }

    // Diagnostic détaillé de la réponse BrawlAPI.
    fun getBrawlerDiagnostic(): String {
        val array = download("/v1/brawlers")
            .optJSONArray("list")
            ?: return "Aucune liste de Brawlers reçue."

        val ids = mutableSetOf<Int>()
        val duplicates = mutableListOf<String>()
        val invalid = mutableListOf<String>()
        val unreleased = mutableListOf<String>()

        var validCount = 0

        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)

            if (item == null) {
                invalid.add("Entrée $index : objet invalide")
                continue
            }

            val id = item.optInt("id")
            val name = item.optString("name", "").trim()

            if (id <= 0 || name.isBlank()) {
                invalid.add("Entrée $index : ID=$id, nom=$name")
                continue
            }

            validCount++

            if (!ids.add(id)) {
                duplicates.add("$name (ID $id)")
            }

            if (!item.optBoolean("released", true)) {
                unreleased.add("$name (ID $id)")
            }
        }

        return buildString {
            append("DIAGNOSTIC BRAWLAPI\n\n")
            append("Entrées reçues : ${array.length()}\n")
            append("Entrées valides : $validCount\n")
            append("Identifiants uniques : ${ids.size}\n")
            append("Doublons : ${duplicates.size}\n")
            append("Non publiés : ${unreleased.size}\n")
            append("Entrées invalides : ${invalid.size}\n\n")

            append("BRAWLERS NON PUBLIÉS\n")
            if (unreleased.isEmpty()) {
                append("Aucun\n")
            } else {
                unreleased.forEach {
                    append("$it\n")
                }
            }

            append("\nDOUBLONS\n")
            if (duplicates.isEmpty()) {
                append("Aucun\n")
            } else {
                duplicates.forEach {
                    append("$it\n")
                }
            }

            append("\nENTRÉES INVALIDES\n")
            if (invalid.isEmpty()) {
                append("Aucune\n")
            } else {
                invalid.forEach {
                    append("$it\n")
                }
            }
        }
    }

    private fun parseFrenchNames(
        locationsText: String,
        translationsText: String
    ): Map<Int, String> {

        val locations = JSONObject(locationsText)
        val translations = JSONObject(translationsText)
        val result = mutableMapOf<Int, String>()

        val keys = locations.keys()

        while (keys.hasNext()) {
            val key = keys.next()
            val location = locations.optJSONObject(key) ?: continue

            val id = location.optInt("id")
            val tid = location.optString("TID")

            if (id == 0 || tid.isBlank()) continue

            val translation = translations.optJSONObject(tid)
                ?: continue

            val frenchName = translation.optString("FR", "")
                .trim()

            if (frenchName.isNotBlank() &&
                frenchName != "null"
            ) {
                result[id] = frenchName
            }
        }

        return result
    }

    private fun applyFrenchNames(
        maps: List<BrawlMap>,
        frenchNames: Map<Int, String>
    ): List<BrawlMap> {
        return maps.map { map ->
            map.copy(
                frenchName = frenchNames[map.id] ?: ""
            )
        }
    }

    private fun downloadFrenchNames(): Map<Int, String> {
        val locations = downloadText("/game/csv_logic/locations")
        val translations = downloadText("/game/localization/fr.json")

        return parseFrenchNames(locations, translations)
    }

    @Synchronized
    fun getMaps(context: Context): List<BrawlMap> {
        val preferences = context.applicationContext
            .getSharedPreferences(CACHE_FILE, Context.MODE_PRIVATE)

        val savedJson = preferences.getString(MAPS_KEY, null)
        val savedTime = preferences.getLong(MAPS_TIME_KEY, 0L)
        val savedFrenchJson =
            preferences.getString(FRENCH_MAPS_KEY, null)
        val savedFrenchTime =
            preferences.getLong(FRENCH_TIME_KEY, 0L)

        val now = System.currentTimeMillis()

        val cachedMaps = if (!savedJson.isNullOrBlank()) {
            try {
                parseMaps(savedJson)
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        var frenchNames = if (!savedFrenchJson.isNullOrBlank()) {
            try {
                val json = JSONObject(savedFrenchJson)
                val result = mutableMapOf<Int, String>()
                val keys = json.keys()

                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = json.optString(key, "")
                    key.toIntOrNull()?.let { id ->
                        if (value.isNotBlank()) result[id] = value
                    }
                }
                result
            } catch (_: Exception) {
                emptyMap()
            }
        } else {
            emptyMap()
        }

        val mapsAreRecent = cachedMaps.isNotEmpty() &&
            now - savedTime < CACHE_DURATION

        val frenchAreRecent = frenchNames.isNotEmpty() &&
            now - savedFrenchTime < CACHE_DURATION

        if (mapsAreRecent && frenchAreRecent) {
            memoryMaps = applyFrenchNames(cachedMaps, frenchNames)
            memoryMapsTime = savedTime
            return memoryMaps
        }

        var maps = cachedMaps

        if (!mapsAreRecent) {
            try {
                val jsonText = downloadText("/v1/maps")
                val downloadedMaps = parseMaps(jsonText)

                if (downloadedMaps.isNotEmpty()) {
                    maps = downloadedMaps
                    preferences.edit()
                        .putString(MAPS_KEY, jsonText)
                        .putLong(MAPS_TIME_KEY, now)
                        .apply()
                }
            } catch (_: Exception) {
                // Conservation du cache existant.
            }
        }

        if (!frenchAreRecent) {
            try {
                frenchNames = downloadFrenchNames()

                if (frenchNames.isNotEmpty()) {
                    val json = JSONObject()
                    frenchNames.forEach { (id, name) ->
                        json.put(id.toString(), name)
                    }

                    preferences.edit()
                        .putString(FRENCH_MAPS_KEY, json.toString())
                        .putLong(FRENCH_TIME_KEY, now)
                        .apply()
                }
            } catch (_: Exception) {
                // Conservation des traductions déjà en cache.
            }
        }

        val result = applyFrenchNames(maps, frenchNames)
        memoryMaps = result
        memoryMapsTime = now

        return result
    }

    @Synchronized
    fun getMaps(): List<BrawlMap> {
        val now = System.currentTimeMillis()

        if (memoryMaps.isNotEmpty() &&
            now - memoryMapsTime < CACHE_DURATION
        ) {
            return memoryMaps
        }

        return try {
            val jsonText = downloadText("/v1/maps")
            val newMaps = parseMaps(jsonText)

            if (newMaps.isEmpty()) {
                throw Exception("Aucune carte reçue")
            }

            memoryMaps = newMaps
            memoryMapsTime = now
            newMaps

        } catch (_: Exception) {
            memoryMaps
        }
    }

    fun getGameModes(): List<BrawlGameMode> {
        val array = download("/v1/gamemodes")
            .optJSONArray("list")
            ?: return emptyList()

        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index)
                ?: return@mapNotNull null

            BrawlGameMode(
                id = item.optInt("id"),
                name = item.optString("name"),
                imageUrl = item.optString("imageUrl"),
                disabled = item.optBoolean("disabled"),
                scHash = item.optString("scHash"),
                tid = item.optString("TID")
            )
        }
    }

    @Synchronized
    fun refreshMaps(context: Context): List<BrawlMap> {
        val preferences = context.applicationContext
            .getSharedPreferences(CACHE_FILE, Context.MODE_PRIVATE)

        preferences.edit()
            .putLong(MAPS_TIME_KEY, 0L)
            .putLong(FRENCH_TIME_KEY, 0L)
            .apply()

        memoryMapsTime = 0L
        return getMaps(context)
    }
}
