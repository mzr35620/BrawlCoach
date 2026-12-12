
package com.example.brawlcoach

import android.content.Context
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class MapImagePreparation(
    val downloaded: Int,
    val alreadyCached: Int,
    val failed: List<String>
)

object MapReferenceImages {

    private const val CONNECT_TIMEOUT = 15000
    private const val READ_TIMEOUT = 20000
    private const val MAX_IMAGE_SIZE = 8 * 1024 * 1024

    private fun cacheDirectory(context: Context): File {
        return File(
            context.applicationContext.cacheDir,
            "map_reference_images"
        ).apply {
            if (!exists()) mkdirs()
        }
    }

    private fun isValidImage(file: File): Boolean {
        if (!file.exists() || file.length() <= 0) {
            return false
        }

        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

            BitmapFactory.decodeFile(file.absolutePath, options)

            options.outWidth > 0 && options.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }

    fun getCachedImage(
        context: Context,
        map: BrawlMap
    ): File? {
        if (map.imageUrl.isBlank()) return null
        if (map.disabled) return null

        val directory = cacheDirectory(context)
        val imageFile = File(directory, "${map.id}.img")
        val urlFile = File(directory, "${map.id}.url")

        val cachedUrl = try {
            if (urlFile.exists()) {
                urlFile.readText()
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }

        if (
            cachedUrl == map.imageUrl &&
            isValidImage(imageFile)
        ) {
            return imageFile
        }

        var connection: HttpURLConnection? = null

        val temporaryFile = File(
            directory,
            "${map.id}.tmp"
        )

        try {
            val imageUrl = URL(map.imageUrl)

            if (
                imageUrl.protocol != "https" &&
                imageUrl.protocol != "http"
            ) {
                return null
            }

            connection = imageUrl.openConnection()
                as HttpURLConnection

            connection.connectTimeout = CONNECT_TIMEOUT
            connection.readTimeout = READ_TIMEOUT
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = true
            connection.setRequestProperty(
                "User-Agent",
                "BrawlCoach Android"
            )

            if (connection.responseCode != 200) {
                return null
            }

            val declaredSize = connection.contentLengthLong

            if (
                declaredSize > MAX_IMAGE_SIZE
            ) {
                return null
            }

            var totalBytes = 0

            connection.inputStream.use { input ->
                temporaryFile.outputStream().use { output ->

                    val buffer = ByteArray(8192)

                    while (true) {
                        val count = input.read(buffer)

                        if (count == -1) break

                        totalBytes += count

                        if (totalBytes > MAX_IMAGE_SIZE) {
                            throw Exception(
                                "Image trop volumineuse"
                            )
                        }

                        output.write(buffer, 0, count)
                    }
                }
            }

            if (!isValidImage(temporaryFile)) {
                return null
            }

            if (imageFile.exists()) {
                imageFile.delete()
            }

            if (!temporaryFile.renameTo(imageFile)) {
                throw Exception(
                    "Impossible d'enregistrer l'image"
                )
            }

            urlFile.writeText(map.imageUrl)

            return imageFile

        } catch (_: Exception) {
            return null

        } finally {
            temporaryFile.delete()
            connection?.disconnect()
        }
    }

    /**
     * À appeler depuis un thread secondaire.
     * Prépare les images de toutes les cartes actives.
     */
    fun prepareAll(
        context: Context,
        maps: List<BrawlMap>
    ): MapImagePreparation {

        var downloaded = 0
        var alreadyCached = 0
        val failed = mutableListOf<String>()

        val activeMaps = maps.filter {
            !it.disabled && it.imageUrl.isNotBlank()
        }

        for (map in activeMaps) {

            val directory = cacheDirectory(context)
            val imageFile = File(
                directory,
                "${map.id}.img"
            )
            val urlFile = File(
                directory,
                "${map.id}.url"
            )

            val cachedUrl = try {
                if (urlFile.exists()) urlFile.readText()
                else ""
            } catch (_: Exception) {
                ""
            }

            val wasCached =
                cachedUrl == map.imageUrl &&
                isValidImage(imageFile)

            val file = getCachedImage(context, map)

            if (file == null) {
                failed.add(map.name)
            } else if (wasCached) {
                alreadyCached++
            } else {
                downloaded++
            }
        }

        return MapImagePreparation(
            downloaded = downloaded,
            alreadyCached = alreadyCached,
            failed = failed
        )
    }
}
