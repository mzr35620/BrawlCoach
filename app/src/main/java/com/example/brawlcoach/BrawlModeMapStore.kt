
package com.example.brawlcoach

data class BrawlModeMapDetection(
    val modeName: String?,
    val mapName: String?,
    val detectedText: String
)

object BrawlModeMapStore {

    @Volatile
    var modes: List<BrawlGameMode> = emptyList()

    @Volatile
    var maps: List<BrawlMap> = emptyList()

    @Volatile
    var latestDetection: BrawlModeMapDetection? = null
        private set

    @Volatile
    var detectionHistory: List<BrawlModeMapDetection> = emptyList()
        private set

    private val historyLock = Any()

    private const val MAX_HISTORY = 10

    fun setReferences(
        newModes: List<BrawlGameMode>,
        newMaps: List<BrawlMap>
    ) {
        modes = newModes
        maps = newMaps
    }

    fun updateDetection(
        detection: BrawlModeMapDetection
    ) {
        synchronized(historyLock) {

            latestDetection = detection

            detectionHistory = (
                listOf(detection) + detectionHistory
            ).take(MAX_HISTORY)
        }
    }

    fun getHistory(): List<BrawlModeMapDetection> {
        synchronized(historyLock) {
            return detectionHistory.toList()
        }
    }

    fun clearDetection() {
        synchronized(historyLock) {
            latestDetection = null
            detectionHistory = emptyList()
        }
    }
}
