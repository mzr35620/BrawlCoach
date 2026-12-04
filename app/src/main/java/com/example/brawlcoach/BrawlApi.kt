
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
    val hash: String = ""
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
            connection.readTimeout = 15000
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

    fun getBrawlers(): List<Brawler> {

        val array = download("/v1/brawlers")
            .optJSONArray("list")
            ?: return emptyList()

        return (0 until array.length()).mapNotNull { index ->

            val item = array.optJSONObject(index)
                ?: return@mapNotNull null

            if (!item.optBoolean("released", true)) {
                return@mapNotNull null
            }

            val rarity = item.optJSONObject("rarity")
            val brawlerClass = item.optJSONObject("class")

            Brawler(
                id = item.optInt("id"),
                name = item.optString("name"),
                imageUrl = item.optString("imageUrl2"),
                rarity = rarity?.optString("name") ?: "",
                className = brawlerClass?.optString("name") ?: "",
                gadgets = readAbilities(item, "gadgets"),
                starPowers = readAbilities(item, "starPowers")
            )
        }
    }

    // Récupération des cartes avec cache local permanent.
    // Les données sont actualisées automatiquement après 6 heures.

    @Synchronized
    fun getMaps(context: Context): List<BrawlMap> {

        val preferences = context.applicationContext
            .getSharedPreferences(CACHE_FILE, Context.MODE_PRIVATE)

        val savedJson = preferences.getString(MAPS_KEY, null)
        val savedTime = preferences.getLong(MAPS_TIME_KEY, 0L)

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

        // Utilisation du cache si les données sont encore récentes.
        if (cachedMaps.isNotEmpty() &&
            now - savedTime < CACHE_DURATION
        ) {
            memoryMaps = cachedMaps
            memoryMapsTime = savedTime
            return cachedMaps
        }

        // Actualisation depuis BrawlAPI.
        return try {

            val jsonText = downloadText("/v1/maps")
            val newMaps = parseMaps(jsonText)

            if (newMaps.isEmpty()) {
                throw Exception("Aucune carte reçue")
            }

            preferences.edit()
                .putString(MAPS_KEY, jsonText)
                .putLong(MAPS_TIME_KEY, now)
                .apply()

            memoryMaps = newMaps
            memoryMapsTime = now

            newMaps

        } catch (error: Exception) {

            // Si Internet échoue, on garde les anciennes cartes.
            if (cachedMaps.isNotEmpty()) {
                cachedMaps
            } else {
                memoryMaps
            }
        }
    }

    // Compatibilité avec les anciens appels getMaps().
    // Cache en mémoire pour ne pas casser le code existant.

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

        } catch (error: Exception) {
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

    // Permet de forcer une actualisation des cartes.

    @Synchronized
    fun refreshMaps(context: Context): List<BrawlMap> {

        val preferences = context.applicationContext
            .getSharedPreferences(CACHE_FILE, Context.MODE_PRIVATE)

        preferences.edit()
            .putLong(MAPS_TIME_KEY, 0L)
            .apply()

        memoryMapsTime = 0L

        return getMaps(context)
    }
}
