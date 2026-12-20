
package com.example.brawlcoach
import android.graphics.BitmapFactory
import android.view.View
import android.widget.ImageView
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.Normalizer
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var visualRecognitionView: TextView

    private lateinit var result: TextView
    private lateinit var diagnosticView: TextView
    private lateinit var gridImageView: ImageView
    private lateinit var loadButton: Button
    private lateinit var captureButton: Button
    private lateinit var statsButton: Button
    private lateinit var diagnosticBrawlerButton: Button

    private var allBrawlers: List<Brawler> = emptyList()
    private var allMaps: List<BrawlMap> = emptyList()
    private var allModes: List<BrawlGameMode> = emptyList()

    private var selectedMode = ""
    private var selectedMap = ""

    private var lastRecommendationKey = ""
    private var statsLoadingMap = ""
    private var statsLoadedMap = ""

    companion object {
        private const val REQUEST_CAPTURE = 2001
    }

    private var receiverRegistered = false

    private val captureReceiver = object : BroadcastReceiver() {

        override fun onReceive(context: Context?, intent: Intent?) {

            if (intent?.action != BrawlCaptureService.ACTION_STATUS) {
                return
            }

            val status = intent.getStringExtra(
                BrawlCaptureService.EXTRA_STATUS
            ) ?: "Analyse en cours..."
            val detectedText = intent.getStringExtra(
    BrawlCaptureService.EXTRA_DETECTED_TEXT
) ?: ""
            val gridImagePath = intent.getStringExtra(
    BrawlCaptureService.EXTRA_GRID_IMAGE_PATH
) ?: ""

if (gridImagePath.isNotBlank()) {
    val cleanImagePath = intent.getStringExtra(
    BrawlCaptureService.EXTRA_CLEAN_IMAGE_PATH
) ?: ""

if (cleanImagePath.isNotBlank() && allBrawlers.isNotEmpty()) {
    analyzeBrawlerImages(cleanImagePath)
}
    val bitmap = BitmapFactory.decodeFile(gridImagePath)

    if (bitmap != null) {
        gridImageView.setImageBitmap(bitmap)
        gridImageView.visibility = View.VISIBLE
    }
}
            if (detectedText.contains("DIAGNOSTIC DE LA GRILLE")) {
    gridDiagnosticText =
        detectedText.substringAfter("DIAGNOSTIC DE LA GRILLE")
            }

            val detection = BrawlModeMapStore.latestDetection

            if (detection != null) {
                selectedMode = detection.modeName ?: ""
                selectedMap = detection.mapName ?: ""
            }

            renderDetectionJournal()

            if (selectedMode.isNotBlank() &&
                allBrawlers.isNotEmpty()
            ) {
                val key = "$selectedMode|$selectedMap"

                if (key != lastRecommendationKey) {
                    lastRecommendationKey = key
                    recommendBrawlers()
                }

                if (selectedMap.isNotBlank()) {
                    loadMapStats(selectedMap)
                } else {
                    BrawlCoachAI.clearMapStats()
                    statsLoadedMap = ""
                    statsLoadingMap = ""
                }

            } else {

                if (selectedMode.isBlank()) {
                    lastRecommendationKey = ""
                }

                result.text =
                    "BRAWL COACH\n\n" +
                    "$status\n\n" +
"$detectedText\n\n" +
                    "Mode : ${selectedMode.ifBlank { "En attente" }}\n" +
                    "Carte : ${selectedMap.ifBlank { "Non reconnue" }}\n\n" +
                    if (allBrawlers.isEmpty()) {
                        "Charge les données BrawlAPI."
                    } else {
                        "En attente de la détection d'un mode."
                    }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.rgb(17, 24, 39))
        }

        val title = TextView(this).apply {
            text = "BRAWL COACH"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 10, 0, 10)
        }

        val subtitle = TextView(this).apply {
            text = "Assistant automatique de draft"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(Color.LTGRAY)
            setPadding(0, 0, 0, 20)
        }

        val overlayButton = Button(this).apply {
            text = "Autoriser la superposition"

            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {

                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )

                } else {

                    startService(
                        Intent(
                            this@MainActivity,
                            OverlayService::class.java
                        )
                    )

                    Toast.makeText(
                        this@MainActivity,
                        "Superposition activée",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        captureButton = Button(this).apply {
            text = "DÉMARRER L'ANALYSE"

            setOnClickListener {
                val intent = createCaptureIntent()

                if (intent == null) {
                    result.text =
                        "La capture nécessite Android 14 ou supérieur."
                    return@setOnClickListener
                }

                result.text =
                    "Autorisation Android demandée.\n\n" +
                    "Choisis uniquement Brawl Stars."

                startActivityForResult(
                    intent,
                    REQUEST_CAPTURE
                )
            }
        }

        loadButton = Button(this).apply {
            text = "CHARGER LES DONNÉES BRAWLAPI"

            setOnClickListener {
                loadBrawlData()
            }
        }
        
diagnosticBrawlerButton = Button(this).apply {
    text = "DIAGNOSTIC BRAWLERS"

    setOnClickListener {
        isEnabled = false
        text = "ANALYSE EN COURS..."

        Thread {
            try {
                val diagnostic = BrawlApi.getBrawlerDiagnostic()

                runOnUiThread {
                    result.text = diagnostic
                    isEnabled = true
                    text = "DIAGNOSTIC BRAWLERS"
                }
            } catch (e: Exception) {
                runOnUiThread {
                    result.text =
                        "Erreur diagnostic : ${e.message}"
                    isEnabled = true
                    text = "RÉESSAYER LE DIAGNOSTIC"
                }
            }
        }.start()
    }
}


        statsButton = Button(this).apply {
            text = "TESTER LES STATISTIQUES BRAWLPRO"

            setOnClickListener {
                testBrawlProStats()
            }
        }

        result = TextView(this).apply {
            text = "Charge les données BrawlAPI pour commencer."
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(12, 30, 12, 30)
        }

        diagnosticView = TextView(this).apply {
            text = "JOURNAL DE DÉTECTION\n\nEn attente des premières analyses."
            textSize = 14f
            gravity = Gravity.START
            setTextColor(Color.rgb(134, 239, 172))
            setPadding(16, 20, 16, 20)
            setBackgroundColor(Color.rgb(31, 41, 55))
        }
        gridImageView = ImageView(this).apply {
    visibility = View.GONE
    adjustViewBounds = true
    scaleType = ImageView.ScaleType.FIT_CENTER
    setBackgroundColor(Color.BLACK)
    setPadding(4, 4, 4, 4)
        }

        content.addView(title)
        content.addView(subtitle)
        content.addView(overlayButton)
        content.addView(captureButton)
        content.addView(loadButton)
        content.addView(statsButton)
        content.addView(diagnosticBrawlerButton)
        content.addView(result)
content.addView(gridImageView)
content.addView(diagnosticView)
visualRecognitionView = TextView(this).apply {
    text = "RECONNAISSANCE VISUELLE\nEn attente de l'analyse..."
    textSize = 14f
    setTextColor(Color.WHITE)
    setPadding(16, 16, 16, 16)
}

content.addView(visualRecognitionView)

        val scrollView = ScrollView(this)
        scrollView.addView(content)

        setContentView(scrollView)

        renderDetectionJournal()
    }

    override fun onStart() {
        super.onStart()

        if (!receiverRegistered) {

            val filter = IntentFilter(
                BrawlCaptureService.ACTION_STATUS
            )

            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(
                    captureReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(captureReceiver, filter)
            }

            receiverRegistered = true
        }
    }

    override fun onResume() {
        super.onResume()

        refreshDetectionJournal()
    }

       override fun onDestroy() {

        if (receiverRegistered) {
            unregisterReceiver(captureReceiver)
            receiverRegistered = false
        }

        super.onDestroy()
    }

    private fun refreshDetectionJournal() {

        val detection = BrawlModeMapStore.latestDetection

        if (detection != null) {

            selectedMode = detection.modeName ?: ""
            selectedMap = detection.mapName ?: ""

            if (selectedMode.isNotBlank() &&
                allBrawlers.isNotEmpty()
            ) {
                val key = "$selectedMode|$selectedMap"

                if (key != lastRecommendationKey) {
                    lastRecommendationKey = key
                    recommendBrawlers()
                }

                if (selectedMap.isNotBlank()) {
                    loadMapStats(selectedMap)
                }
            }
        }

        renderDetectionJournal()
    }
    private var gridDiagnosticText = ""

    
private fun renderDetectionJournal() {

    if (!::diagnosticView.isInitialized) {
        return
    }

    val history = BrawlModeMapStore.getHistory()
    val latest = BrawlModeMapStore.latestDetection

    diagnosticView.text = buildString {

        append("JOURNAL DE DÉTECTION\n")
        append("==============================\n\n")

        if (latest == null || history.isEmpty()) {

            append("Aucune détection enregistrée.\n\n")
            append("Démarre l'analyse pour commencer.")

        } else {

            append("DERNIÈRE DÉTECTION\n\n")

            append("Mode : ${latest.modeName ?: "Non reconnu"}\n")
            append("Carte : ${latest.mapName ?: "Non reconnue"}\n\n")

            append("TEXTE LU PAR L'OCR\n\n")

            append(
                latest.detectedText
                    .take(1500)
                    .ifBlank { "Aucun texte OCR détecté." }
            )

            append("\n\n")
            append("==============================\n")
            append("HISTORIQUE DES ANALYSES\n\n")

            history.forEachIndexed { index, detection ->

                append("Analyse ${index + 1}\n")
                append("Mode : ${detection.modeName ?: "Non reconnu"}\n")
                append("Carte : ${detection.mapName ?: "Non reconnue"}\n")

                append(
                    "OCR : ${
                        detection.detectedText
                            .take(350)
                            .ifBlank { "Aucun texte" }
                    }\n"
                )

                append("------------------------------\n")
            }

            append("\n")
            append("${history.size} analyse(s) conservée(s).")
        }

        if (gridDiagnosticText.isNotBlank()) {
            append("\n\nDIAGNOSTIC DE LA GRILLE\n")
            append(gridDiagnosticText)
        }
    }
}


    private fun createCaptureIntent(): Intent? {

        if (Build.VERSION.SDK_INT < 34) {
            return null
        }

        val manager = getSystemService(
            MEDIA_PROJECTION_SERVICE
        ) as MediaProjectionManager

        return manager.createScreenCaptureIntent(
            MediaProjectionConfig.createConfigForUserChoice()
        )
    }

    @Deprecated("Utilisé pour recevoir l'autorisation MediaProjection")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode != REQUEST_CAPTURE) {
            return
        }

        if (resultCode == Activity.RESULT_OK && data != null) {

            val serviceIntent = Intent(
                this,
                BrawlCaptureService::class.java
            ).apply {
                putExtra(
                    BrawlCaptureService.EXTRA_RESULT_CODE,
                    resultCode
                )

                putExtra(
                    BrawlCaptureService.EXTRA_DATA,
                    data
                )
            }

            try {

                if (Build.VERSION.SDK_INT >= 26) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }

                result.text =
                    "Capture démarrée.\n\n" +
                    "En attente de la détection du mode."

            } catch (e: Exception) {

                result.text =
                    "Erreur au démarrage : ${e.message}"
            }

        } else {

            result.text =
                "Autorisation refusée ou annulée."
        }
    }

    
private fun loadBrawlData() {

    loadButton.isEnabled = false
    loadButton.text = "CHARGEMENT..."
    result.text = "Connexion à BrawlAPI..."

    Thread {

        try {

            val brawlers = BrawlApi.getBrawlers()
            val maps = BrawlApi.getMaps(this@MainActivity)
            val modes = BrawlApi.getGameModes()

            // TEST : téléchargement des images de 5 cartes actives
            val imagePreparation = MapReferenceImages.prepareAll(
                this@MainActivity,
                maps.filter { !it.disabled }.take(5)
            )

            val brawlerImagePreparation = BrawlerReferenceImages.prepareAll(
    this@MainActivity,
                brawlers
)

            runOnUiThread {

                allBrawlers = brawlers
                allMaps = maps.filter { !it.disabled }
                allModes = modes.filter { !it.disabled }

                BrawlModeMapStore.setReferences(
                    newModes = allModes,
                    newMaps = allMaps
                )

                loadButton.isEnabled = true
                loadButton.text = "ACTUALISER LES DONNÉES"

                if (selectedMode.isNotBlank()) {
                    lastRecommendationKey = ""
                    recommendBrawlers()

                    if (selectedMap.isNotBlank()) {
                        loadMapStats(selectedMap)
                    }
                } else {
                    result.text =
                        "DONNÉES CHARGÉES !\n\n" +
                        "Brawlers : ${allBrawlers.size}\n" +
                        "Cartes : ${allMaps.size}\n" +
                        "Modes : ${allModes.size}\n\n" +
                        "Tu peux démarrer l'analyse de Brawl Stars."
                }

                val imageStatus =
                    "\n\nTEST DES IMAGES DE CARTES\n" +
                    "Téléchargées : ${imagePreparation.downloaded}\n" +
                    "Déjà en cache : ${imagePreparation.alreadyCached}\n" +
                    "Échecs : ${imagePreparation.failed.size}" +
                    if (imagePreparation.failed.isNotEmpty()) {
                        "\nCartes en échec : ${imagePreparation.failed.joinToString(", ")}"
                    } else {
                        ""
                    }

                result.append(imageStatus)

result.append(
    "\n\nTEST DES PORTRAITS BRAWLERS\n" +
    "Téléchargés : ${brawlerImagePreparation.downloaded}\n" +
    "Déjà en cache : ${brawlerImagePreparation.alreadyCached}\n" +
    "Échecs : ${brawlerImagePreparation.failed.size}"
)

renderDetectionJournal()
            }

        } catch (e: Exception) {

            runOnUiThread {

                loadButton.isEnabled = true
                loadButton.text = "RÉESSAYER"

                result.text =
                    "Erreur BrawlAPI : ${e.message}"
            }
        }

    }.start()
}


    private fun normalizeMapSlug(value: String): String {
        return Normalizer.normalize(
            value.lowercase(Locale.ROOT),
            Normalizer.Form.NFD
        )
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
    }


private fun loadMapStats(mapName: String) {
    val mapKey = normalizeMapSlug(mapName)

    if (mapKey.isBlank()) return

    if (statsLoadedMap == mapKey ||
        statsLoadingMap == mapKey
    ) {
        return
    }

    statsLoadingMap = mapKey
    BrawlCoachAI.clearMapStats()
    statsLoadedMap = ""

    result.text =
        "Récupération des statistiques BrawlPro...\n\n" +
        "Carte : $mapName"

    Thread {
        try {
            val stats = BrawlProStats.fetchMapStats(mapKey)

            runOnUiThread {
                statsLoadingMap = ""

                if (normalizeMapSlug(selectedMap) != mapKey) {
                    return@runOnUiThread
                }

                // Évite de relancer la même recherche à chaque capture.
                statsLoadedMap = mapKey

                if (stats.isNotEmpty()) {
                    BrawlCoachAI.setMapStats(
                        mapName = selectedMap,
                        stats = stats
                    )

                    lastRecommendationKey =
                        "$selectedMode|$selectedMap|stats"

                    recommendBrawlers()
                } else {
                    BrawlCoachAI.clearMapStats()

                    result.text =
                        "Aucune statistique BrawlPro exploitable " +
                        "pour $mapName.\n\n" +
                        "Aucun classement artificiel ne sera affiché."
                }
            }
        } catch (e: Exception) {
            runOnUiThread {
                statsLoadingMap = ""

                if (normalizeMapSlug(selectedMap) == mapKey) {
                    statsLoadedMap = mapKey
                    BrawlCoachAI.clearMapStats()

                    result.text =
                        "BrawlPro indisponible pour $mapName.\n\n" +
                        "Aucun classement artificiel ne sera affiché.\n\n" +
                        "Erreur : ${e.javaClass.simpleName}"
                }
            }
        }
    }.start()
}


    private fun testBrawlProStats() {

        statsButton.isEnabled = false
        statsButton.text = "RÉCUPÉRATION..."
        result.text =
            "Connexion à BrawlPro...\n\n" +
            "Test de la carte Undermine."

        Thread {

            try {

                val stats = BrawlProStats.fetchMapStats("undermine")

                runOnUiThread {

                    statsButton.isEnabled = true
                    statsButton.text = "RETENTER LE TEST BRAWLPRO"

                    if (stats.isNotEmpty()) {

                        BrawlCoachAI.setMapStats(
                            mapName = "Undermine",
                            stats = stats
                        )

                        statsLoadedMap = "undermine"

                        if (normalizeMapSlug(selectedMap) == "undermine" &&
                            selectedMode.isNotBlank()
                        ) {
                            lastRecommendationKey =
                                "$selectedMode|$selectedMap|stats"
                            recommendBrawlers()
                        }
                    }

                    result.text = buildString {

                        append("TEST BRAWLPRO\n\n")
                        append("Carte : Undermine\n\n")

                        if (stats.isEmpty()) {
                            append(
                                "Aucune statistique exploitable trouvée.\n\n" +
                                "Le format de la page devra être vérifié."
                            )
                        } else {

                            append("${stats.size} combattants récupérés.\n\n")

                            stats.take(15).forEachIndexed { index, stat ->

                                append("${index + 1}. ${stat.name}\n")
                                append("Victoires : ${stat.winRate}%\n")
                                append("Joueur vedette : ${stat.starPlayerRate}%\n")
                                append("Sélections : ${stat.picks}\n\n")
                            }

                            append(
                                "Statistiques transmises à Brawl Coach " +
                                "pour la carte Undermine."
                            )
                        }
                    }
                }

            } catch (e: Exception) {

                runOnUiThread {

                    statsButton.isEnabled = true
                    statsButton.text = "RETENTER LE TEST BRAWLPRO"

                    result.text =
                        "ERREUR BRAWLPRO\n\n${e.javaClass.simpleName}\n${e.message}"
                }
            }

        }.start()
    }
    private fun analyzeBrawlerImages(imagePath: String) {

    if (allBrawlers.isEmpty()) {
        visualRecognitionView.text =
            "En attente des données BrawlAPI."
        return
    }

    visualRecognitionView.text =
        "ANALYSE VISUELLE EN COURS..."

    Thread {

        val bitmap = BitmapFactory.decodeFile(imagePath)

        if (bitmap == null) {
            runOnUiThread {
                visualRecognitionView.text =
                    "Impossible de lire l'image capturée."
            }
            return@Thread
        }

        val recognitions = try {
            DraftRecognitionEngine.analyze(
                context = this,
                bitmap = bitmap,
                brawlers = allBrawlers,
                minimumSimilarity = 70
            )
        } finally {
            bitmap.recycle()
        }

        runOnUiThread {

            visualRecognitionView.text = buildString {

                append("RECONNAISSANCE VISUELLE\n\n")

 if (recognitions.isEmpty()) {
    append("Aucun Brawler reconnu dans la grille.\n")
} else {

                    recognitions.forEach { recognition ->

                        append("${recognition.cell.regionName} ")
                        append(
                            "- ligne ${recognition.cell.row + 1}, "
                        )
                        append(
                            "colonne ${recognition.cell.column + 1}\n"
                        )

                        recognition.matches.forEach { match ->
                            append(
                                "${match.brawler.name} : " +
                                "${match.similarityPercent}%\n"
                            )
                        }

                        append("\n")
                    }
                }
            }
        }

    }.start()
    }

    private fun recommendBrawlers() {

        if (allBrawlers.isEmpty()) {
            result.text = "Charge d'abord les données BrawlAPI."
            return
        }

        if (selectedMode.isBlank()) {
            result.text = "En attente de la détection du mode."
            return
        }

                val recommendations = BrawlCoachAI.recommend(
            brawlers = allBrawlers,
            modeName = selectedMode,
            mapName = selectedMap,
            allies = emptyList(),
            enemies = emptyList(),
            limit = 3
        )
                val overlayIntent = Intent(
    OverlayService.ACTION_RECOMMENDATIONS
).apply {
    setPackage(packageName)

    putStringArrayListExtra(
        OverlayService.EXTRA_RECOMMENDATIONS,
        ArrayList(
            recommendations.map {
                it.brawler.name
            }
        )
    )
}

sendBroadcast(overlayIntent)

        if (recommendations.isEmpty()) {
            result.text = "Aucune recommandation disponible pour ce mode."
            return
        }

        val output = StringBuilder()
        output.append("TOP 3 DES BRAWLERS\n\n")

        recommendations.forEachIndexed { index, recommendation ->
            output.append("${index + 1}. ${recommendation.brawler.name}\n")
            output.append("Score : ${recommendation.score}/100\n")

            if (recommendation.reasons.isNotEmpty()) {
                recommendation.reasons.forEach { reason ->
                    output.append("• $reason\n")
                }
            }

            output.append("\n")
        }

                result.text = output.toString()
    }

}
