package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.RoutePointItem
import com.example.ui.components.MapTileStyle
import com.example.ui.components.RunRoutePhotoPin
import com.example.utils.Route3dVideoExporter
import com.example.utils.TileCache
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Route3dVideoExporterTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        TileCache.init(app)
    }

    @After
    fun tearDown() {
        // Isolamento gerenciado pelo Robolectric
    }

    private fun createFlyoverHeaderPaints(): Triple<Paint, Paint, Paint> {
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB8C7DC.toInt()
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF00E5FF.toInt()
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            textAlign = Paint.Align.LEFT
        }
        return Triple(titlePaint, metaPaint, badgePaint)
    }

    @Test
    fun `route km pins use compact K labels suppress last whole km within 150m and support sub-1km and 10K+ runs`() {
        val pts = (0..50).map { i -> Pair(-9.9750 + i * 0.0009, -67.8243) }
        val projection = Route3dVideoExporter.computeProjection(pts, 720f, 1280f)
        val screenPts = Route3dVideoExporter.projectPointsToScreen(pts, projection, 720f, 1280f)
        val ptBr = Locale.forLanguageTag("pt-BR")

        // 4,76 km -> 1K..4K + 4,76 km
        val pins476 = Route3dVideoExporter.buildRouteKmPins(pts, screenPts, 4760, ptBr)
        assertEquals(listOf("1K", "2K", "3K", "4K", "4,76 km"), pins476.map { it.label })
        assertTrue(pins476.last().isFinishPin)

        // 5,05 km (< 150m apos 5 km) -> omite 5K, gera 1K..4K + 5,05 km
        val pins505 = Route3dVideoExporter.buildRouteKmPins(pts, screenPts, 5050, ptBr)
        assertEquals(listOf("1K", "2K", "3K", "4K", "5,05 km"), pins505.map { it.label })
        assertTrue(pins505.last().isFinishPin)
        assertEquals(1.0f, pins505.last().triggerProgress, 0.0001f)
        assertTrue(pins505.dropLast(1).none { it.isFinishPin })

        // 5,20 km (>= 150m apos 5 km) -> mantem 1K..5K + 5,20 km
        val pins520 = Route3dVideoExporter.buildRouteKmPins(pts, screenPts, 5200, ptBr)
        assertEquals(listOf("1K", "2K", "3K", "4K", "5K", "5,20 km"), pins520.map { it.label })

        // Corrida 10K+ (10,40 km) -> inclui 10K com fonte levemente reduzida para caber na gota
        val pins1040 = Route3dVideoExporter.buildRouteKmPins(pts, screenPts, 10_400, ptBr)
        assertEquals("10K", pins1040[9].label)
        assertEquals("10,40 km", pins1040.last().label)
        assertTrue(
            "Fonte de 3 caracteres (10K) deve ser menor que de 2 caracteres (1K)",
            Route3dVideoExporter.kmPinTextSize("10K") < Route3dVideoExporter.kmPinTextSize("1K")
        )

        // Corrida < 1 km -> apenas marcador de distancia final
        val pinsShort = Route3dVideoExporter.buildRouteKmPins(pts, screenPts, 780, ptBr)
        assertEquals(listOf("0,78 km"), pinsShort.map { it.label })
        assertTrue(pinsShort.single().isFinishPin)

        // Valida construcao dos Paths de gota invertida e etiqueta de chegada com ponteiro
        assertFalse(Route3dVideoExporter.buildTeardropPinPath(360f, 640f).isEmpty)
        assertFalse(Route3dVideoExporter.buildFinishTagPath(360f, 640f, 360f, 124f).isEmpty)
    }

    @Test
    fun `timeline duration is slower and pin rise animation progresses smoothly over 12 frames`() {
        val timeline5k = Route3dVideoExporter.buildTimelineFrames(sortedPhotos = emptyList(), distanceMeters = 5000)
        val outroTagged5k = timeline5k.filter { it.outroFrameIndex >= 0 }
        val flyCount5k = timeline5k.size - outroTagged5k.size
        assertTrue("Voo 5k deve ter pelo menos 330 frames (teve $flyCount5k)", flyCount5k >= 330)
        assertEquals("Outro deve ter exatamente 66 frames (2.2s)", 66, outroTagged5k.size)
        assertEquals(66, Route3dVideoExporter.OUTRO_FRAMES)
        assertEquals(0, outroTagged5k.first().outroFrameIndex)
        assertEquals(65, outroTagged5k.last().outroFrameIndex)

        val timeline21k = Route3dVideoExporter.buildTimelineFrames(sortedPhotos = emptyList(), distanceMeters = 21_100)
        val flyCount21k = timeline21k.count { it.outroFrameIndex < 0 }
        assertTrue("Voo 21k deve atingir teto de 420 frames (teve $flyCount21k)", flyCount21k >= 420)

        // Transicao do outro: fade-out das 3 metricas do topo (~12 frames) + subida do rodape (~15 frames) + pausa estatica
        val duringFlight = Route3dVideoExporter.computeOutroOverlayState(outroFrameIndex = -1)
        assertEquals(1f, duringFlight.topMetricsAlpha, 0.001f)
        assertEquals(0f, duringFlight.bottomHighlightAlpha, 0.001f)
        assertEquals(48f, duringFlight.bottomTranslationY, 0.001f)

        val outroStart = Route3dVideoExporter.computeOutroOverlayState(outroFrameIndex = 0)
        val outroMid = Route3dVideoExporter.computeOutroOverlayState(outroFrameIndex = 6)
        val outroTopGone = Route3dVideoExporter.computeOutroOverlayState(outroFrameIndex = 11)
        val outroSettled = Route3dVideoExporter.computeOutroOverlayState(outroFrameIndex = 14)
        val outroLast = Route3dVideoExporter.computeOutroOverlayState(outroFrameIndex = 65)

        assertTrue(outroStart.topMetricsAlpha < 1f && outroMid.topMetricsAlpha < outroStart.topMetricsAlpha)
        assertEquals(0f, outroTopGone.topMetricsAlpha, 0.001f)
        assertTrue(outroStart.bottomHighlightAlpha > 0f && outroMid.bottomHighlightAlpha > outroStart.bottomHighlightAlpha)
        assertTrue(outroMid.bottomTranslationY < outroStart.bottomTranslationY)
        assertEquals(1f, outroSettled.bottomHighlightAlpha, 0.001f)
        assertEquals(0f, outroSettled.bottomTranslationY, 0.001f)
        assertEquals(1f, outroLast.bottomHighlightAlpha, 0.001f)
        assertEquals(0f, outroLast.bottomTranslationY, 0.001f)
        assertEquals(0f, outroLast.topMetricsAlpha, 0.001f)

        // Progresso da animacao de subida dos marcadores ao longo dos 12 frames
        val before = Route3dVideoExporter.computePinAnimationState(currentFrameIdx = 99, triggerFrameIdx = 100)
        assertFalse(before.visible)
        assertEquals(0f, before.alpha, 0.001f)

        val start = Route3dVideoExporter.computePinAnimationState(currentFrameIdx = 100, triggerFrameIdx = 100)
        val mid = Route3dVideoExporter.computePinAnimationState(currentFrameIdx = 105, triggerFrameIdx = 100)
        val done = Route3dVideoExporter.computePinAnimationState(currentFrameIdx = 111, triggerFrameIdx = 100)
        val after = Route3dVideoExporter.computePinAnimationState(currentFrameIdx = 150, triggerFrameIdx = 100)

        assertTrue(start.visible && mid.visible && done.visible && after.visible)
        assertTrue("Alpha deve crescer durante fade-in", start.alpha < mid.alpha && mid.alpha <= done.alpha)
        assertTrue("Altura deve subir no inicio da animacao", start.riseFraction < mid.riseFraction)
        assertEquals(1f, done.alpha, 0.001f)
        assertEquals(1f, done.riseFraction, 0.001f)
        assertEquals(1f, after.riseFraction, 0.001f)
    }

    @Test
    fun `speed ramp slows smoothly around intermediate km pins without stalling and preserves strict monotonicity and photo stops`() {
        val timeline5k = Route3dVideoExporter.buildTimelineFrames(
            sortedPhotos = emptyList(),
            distanceMeters = 5_000
        )
        val flyFrames = timeline5k.filter { it.outroFrameIndex < 0 }
        assertTrue(flyFrames.size >= Route3dVideoExporter.BASE_FLY_FRAMES_SHORT)
        assertTrue(flyFrames.size <= Route3dVideoExporter.MAX_FLY_FRAMES_WITH_RAMP)
        assertEquals(0f, flyFrames.first().progress, 0.0001f)
        assertEquals(1f, flyFrames.last().progress, 0.0001f)

        // Monotonicidade estrita (sem congelamento nem retrocesso) em todo o voo sem fotos
        for (i in 1 until flyFrames.size) {
            val delta = flyFrames[i].progress - flyFrames[i - 1].progress
            assertTrue("Delta de progress no frame $i deve ser > 0 (foi $delta)", delta > 0f)
        }

        fun avgDeltaAround(targetProgress: Float, halfWindow: Float = 0.012f): Float {
            val deltas = mutableListOf<Float>()
            for (i in 1 until flyFrames.size) {
                val mid = (flyFrames[i].progress + flyFrames[i - 1].progress) * 0.5f
                if (abs(mid - targetProgress) <= halfWindow) {
                    deltas.add(flyFrames[i].progress - flyFrames[i - 1].progress)
                }
            }
            assertTrue("Janela em torno de $targetProgress precisa ter amostras", deltas.isNotEmpty())
            return deltas.average().toFloat()
        }

        // 5000 m -> 1K em 0.20, 2K em 0.40; trechos livres em 0.30 e 0.50
        val avgNear1k = avgDeltaAround(0.20f)
        val avgNear2k = avgDeltaAround(0.40f)
        val avgCruise15 = avgDeltaAround(0.30f)
        val avgCruise25 = avgDeltaAround(0.50f)

        assertTrue("1K deve desacelerar claramente vs cruzeiro ($avgNear1k vs $avgCruise15)", avgNear1k < avgCruise15 * 0.55f)
        assertTrue("2K deve desacelerar claramente vs cruzeiro ($avgNear2k vs $avgCruise25)", avgNear2k < avgCruise25 * 0.55f)
        assertTrue("1K nao deve estagnar proximo de zero", avgNear1k > avgCruise15 * 0.25f)
        assertTrue("2K nao deve estagnar proximo de zero", avgNear2k > avgCruise25 * 0.25f)

        // Preserva exatamente a posicao das pausas de fotos georreferenciadas e monotonicidade nao decrescente
        val photo1 = RunRoutePhotoPin(
            id = "p1",
            uriString = "content://photo/1",
            progress = 0.35f,
            lat = -9.975,
            lon = -67.824,
            distanceKmAtPoint = 1.75f,
            paceLabelAtPoint = "5:10 /km"
        )
        val photo2 = RunRoutePhotoPin(
            id = "p2",
            uriString = "content://photo/2",
            progress = 0.72f,
            lat = -9.972,
            lon = -67.821,
            distanceKmAtPoint = 3.60f,
            paceLabelAtPoint = "5:05 /km"
        )
        val timelineWithPhotos = Route3dVideoExporter.buildTimelineFrames(
            sortedPhotos = listOf(photo1, photo2),
            distanceMeters = 5_000
        )
        for (i in 1 until timelineWithPhotos.size) {
            assertTrue(
                "Progress deve ser monotonico crescente/nao-decrescente no frame $i",
                timelineWithPhotos[i].progress >= timelineWithPhotos[i - 1].progress
            )
        }
        val p1Frames = timelineWithPhotos.filter { it.activePhotoPin?.id == "p1" }
        val p2Frames = timelineWithPhotos.filter { it.activePhotoPin?.id == "p2" }
        assertTrue(p1Frames.isNotEmpty())
        assertTrue(p2Frames.isNotEmpty())
        assertTrue(p1Frames.all { abs(it.progress - 0.35f) < 0.0001f })
        assertTrue(p2Frames.all { abs(it.progress - 0.72f) < 0.0001f })
    }

    @Test
    fun `speed ramp is linear for sub-1km runs and attenuated within frame cap for 10km+ and 21km runs`() {
        // Corrida < 1 km (780 m): sem KMs intermediarios -> avanco linear puro e 330 frames de voo
        val timelineShort = Route3dVideoExporter.buildTimelineFrames(
            sortedPhotos = emptyList(),
            distanceMeters = 780
        )
        val flyShort = timelineShort.filter { it.outroFrameIndex < 0 }
        assertEquals(Route3dVideoExporter.BASE_FLY_FRAMES_SHORT, flyShort.size)
        val expectedLinearDelta = 1f / (flyShort.size - 1).toFloat()
        for (i in 1 until flyShort.size) {
            val delta = flyShort[i].progress - flyShort[i - 1].progress
            assertEquals("Corrida < 1 km deve manter passo linear constante", expectedLinearDelta, delta, 0.0005f)
        }

        // Corrida 10,4 km (10 KMs intermediarios) e 21,1 km (20 KMs intermediarios): atenuacao progressiva e dentro do teto
        val timeline5k = Route3dVideoExporter.buildTimelineFrames(emptyList(), distanceMeters = 5_000)
        val timeline10k = Route3dVideoExporter.buildTimelineFrames(emptyList(), distanceMeters = 10_400)
        val timeline21k = Route3dVideoExporter.buildTimelineFrames(emptyList(), distanceMeters = 21_100)

        val fly5k = timeline5k.filter { it.outroFrameIndex < 0 }
        val fly10k = timeline10k.filter { it.outroFrameIndex < 0 }
        val fly21k = timeline21k.filter { it.outroFrameIndex < 0 }

        assertTrue("Voo 10k deve respeitar teto seguro", fly10k.size <= Route3dVideoExporter.MAX_FLY_FRAMES_WITH_RAMP)
        assertTrue("Voo 21k deve respeitar teto seguro", fly21k.size <= Route3dVideoExporter.MAX_FLY_FRAMES_WITH_RAMP)
        assertEquals(Route3dVideoExporter.OUTRO_FRAMES, timeline10k.count { it.outroFrameIndex >= 0 })
        assertEquals(Route3dVideoExporter.OUTRO_FRAMES, timeline21k.count { it.outroFrameIndex >= 0 })

        fun minToMaxStepRatio(frames: List<Route3dVideoExporter.ExportTimelineFrame>): Float {
            val deltas = (1 until frames.size).map { i -> frames[i].progress - frames[i - 1].progress }
            assertTrue(deltas.all { it > 0f })
            return deltas.min() / deltas.max()
        }

        val ratio5k = minToMaxStepRatio(fly5k)
        val ratio10k = minToMaxStepRatio(fly10k)
        val ratio21k = minToMaxStepRatio(fly21k)

        assertTrue("5k deve desacelerar ate ~32%-38% do cruzeiro (foi $ratio5k)", ratio5k in 0.30f..0.40f)
        assertTrue("10k (>8 KMs) deve atenuar desaceleracao em relacao a 5k ($ratio10k vs $ratio5k)", ratio10k > ratio5k + 0.05f)
        assertTrue("21k deve atenuar ainda mais (~55%-65% do cruzeiro, foi $ratio21k)", ratio21k >= 0.54f && ratio21k < 0.72f)
    }

    @Test
    fun `bearing smoothing crosses 350 to 10 degrees via shortest arc and returns to 0 in outro`() {
        val delta = Route3dVideoExporter.shortestAngleDeltaDeg(350f, 10f)
        assertEquals(20f, delta, 0.01f)

        val stepMid = Route3dVideoExporter.lerpAngleShortestArc(350f, 10f, 0.5f)
        assertEquals(0f, stepMid, 0.01f)

        val stepQuarter = Route3dVideoExporter.lerpAngleShortestArc(175f, -175f, 0.5f)
        assertEquals(180f, abs(stepQuarter), 0.01f)

        val screenPts = listOf(
            Pair(360f, 900f),
            Pair(345f, 800f),
            Pair(335f, 700f),
            Pair(340f, 600f),
            Pair(355f, 500f),
            Pair(375f, 400f)
        )
        val timeline = (0..60).map { idx ->
            Route3dVideoExporter.ExportTimelineFrame(
                progress = idx / 60f,
                activePhotoPin = null,
                popupScale = 0f
            )
        } + List(15) {
            Route3dVideoExporter.ExportTimelineFrame(
                progress = 1f,
                activePhotoPin = null,
                popupScale = 0f
            )
        }

        val bearings = Route3dVideoExporter.precomputeSmoothedTimelineBearings(
            timeline = timeline,
            screenPoints = screenPts,
            totalDistanceMeters = 1000
        )

        assertEquals(timeline.size, bearings.size)
        for (i in 1 until bearings.size) {
            val frameJump = abs(Route3dVideoExporter.shortestAngleDeltaDeg(bearings[i - 1], bearings[i]))
            assertTrue("Salto angular excessivo no frame $i: $frameJump graus", frameJump < 25f)
        }
        assertEquals(0f, bearings.last(), 0.001f)
    }

    @Test
    fun `live Flyover metrics update across progress with elevation gain when altitude varies`() {
        val itemsWithAltitude = listOf(
            RoutePointItem(lat = -9.9750, lon = -67.8243, timestamp = 0L, speed = 3.2f, altitude = 150.0),
            RoutePointItem(lat = -9.9740, lon = -67.8235, timestamp = 40_000L, speed = 3.3f, altitude = 162.0),
            RoutePointItem(lat = -9.9730, lon = -67.8227, timestamp = 80_000L, speed = 3.1f, altitude = 158.0),
            RoutePointItem(lat = -9.9720, lon = -67.8219, timestamp = 120_000L, speed = 3.4f, altitude = 178.0),
            RoutePointItem(lat = -9.9710, lon = -67.8211, timestamp = 160_000L, speed = 3.2f, altitude = 190.0)
        )
        val ptBr = Locale.forLanguageTag("pt-BR")

        val m0 = Route3dVideoExporter.computeLiveFlyoverMetrics(
            progress = 0f,
            effectiveItems = itemsWithAltitude,
            distanceMeters = 5000,
            avgPaceSecPerKm = 310,
            sessionDurationSec = 1550,
            locale = ptBr
        )
        val mMid = Route3dVideoExporter.computeLiveFlyoverMetrics(
            progress = 0.5f,
            effectiveItems = itemsWithAltitude,
            distanceMeters = 5000,
            avgPaceSecPerKm = 310,
            sessionDurationSec = 1550,
            locale = ptBr
        )
        val mEnd = Route3dVideoExporter.computeLiveFlyoverMetrics(
            progress = 1f,
            effectiveItems = itemsWithAltitude,
            distanceMeters = 5000,
            avgPaceSecPerKm = 310,
            sessionDurationSec = 1550,
            locale = ptBr
        )

        assertTrue(m0.usesElevation)
        assertEquals("RITMO", m0.paceLabel)
        assertEquals("ELEVAÇÃO", m0.middleLabel)
        assertEquals("DISTÂNCIA", m0.distanceLabel)

        assertEquals("0,00 km", m0.distanceValue)
        assertEquals("2,50 km", mMid.distanceValue)
        assertEquals("5,00 km", mEnd.distanceValue)
        assertEquals("0 m", m0.middleValue)
        assertEquals("12 m", mMid.middleValue)
        assertEquals("44 m", mEnd.middleValue)
        assertEquals("5:10 /km", mEnd.paceValue)
        assertTrue(m0.paceValue.endsWith("/km"))
    }

    @Test
    fun `live Flyover metrics fallback to elapsed TIME when altitude is missing or flat`() {
        val flatItems = listOf(
            RoutePointItem(lat = -9.9750, lon = -67.8243, timestamp = 1000L, speed = 3.0f, altitude = null),
            RoutePointItem(lat = -9.9740, lon = -67.8235, timestamp = 2000L, speed = 3.0f, altitude = null),
            RoutePointItem(lat = -9.9730, lon = -67.8227, timestamp = 3000L, speed = 3.0f, altitude = null)
        )
        val ptBr = Locale.forLanguageTag("pt-BR")

        val m0 = Route3dVideoExporter.computeLiveFlyoverMetrics(
            progress = 0f,
            effectiveItems = flatItems,
            distanceMeters = 10000,
            avgPaceSecPerKm = 360,
            sessionDurationSec = 3725,
            locale = ptBr
        )
        val mMid = Route3dVideoExporter.computeLiveFlyoverMetrics(
            progress = 0.5f,
            effectiveItems = flatItems,
            distanceMeters = 10000,
            avgPaceSecPerKm = 360,
            sessionDurationSec = 3725,
            locale = ptBr
        )
        val mEnd = Route3dVideoExporter.computeLiveFlyoverMetrics(
            progress = 1f,
            effectiveItems = flatItems,
            distanceMeters = 10000,
            avgPaceSecPerKm = 360,
            sessionDurationSec = 3725,
            locale = ptBr
        )

        assertFalse(m0.usesElevation)
        assertEquals("TEMPO", m0.middleLabel)
        assertEquals("00:00", m0.middleValue)
        assertEquals("31:03", mMid.middleValue)
        assertEquals("1:02:05", mEnd.middleValue)
        assertEquals("5,00 km", mMid.distanceValue)
        assertEquals("10,00 km", mEnd.distanceValue)
        assertEquals("6:00 /km", mEnd.paceValue)
    }

    @Test
    fun `Flyover header layout ellipsizes meta and title without overlapping MAX RUN 3D badge`() {
        val (titlePaint, metaPaint, badgePaint) = createFlyoverHeaderPaints()
        val layout = Route3dVideoExporter.buildHeaderTextLayout(
            canvasWidth = 720f,
            cityStateLabel = "Rio Branco - AC, Brasil (Parque da Maternidade)",
            sessionTitle = "Movimento UFAC 2026 — Corrida Oficial de Rua 10K Noturna Extra Longa",
            dateStr = "29 nov 2026 • 07:15",
            titlePaint = titlePaint,
            metaPaint = metaPaint,
            badgePaint = badgePaint
        )

        assertEquals("MAX RUN 3D", layout.badgeText)
        assertFalse(layout.titleText.contains("\uD83D\uDCCD"))
        assertFalse(layout.badgeText.contains("\uD83C\uDFA5"))

        val measuredMetaWidth = metaPaint.measureText(layout.metaText)
        val measuredTitleWidth = titlePaint.measureText(layout.titleText)
        assertTrue(measuredMetaWidth <= layout.maxMetaWidth + 0.5f)
        assertTrue(measuredTitleWidth <= layout.maxTitleWidth + 0.5f)

        val badgeRightEdge = 40f + badgePaint.measureText(layout.badgeText)
        val metaLeftEdge = (720f - 40f) - measuredMetaWidth
        assertTrue(metaLeftEdge >= badgeRightEdge + 15.5f)
    }

    @Test
    fun `loadMapTiles loads cached tiles via TileCache without recycling them and caps tile count`() = runBlocking {
        val provider = Route3dVideoExporter.resolveProviderKey(MapTileStyle.SATELLITE)
        assertEquals("satellite", provider)

        val tileA = Route3dVideoExporter.TileCoord(x = 20480, y = 34560, z = 16)
        val tileB = Route3dVideoExporter.TileCoord(x = 20481, y = 34560, z = 16)
        val bmpA = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(34, 139, 34))
        }
        val bmpB = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(60, 120, 180))
        }

        val keyA = TileCache.buildKey(provider, tileA.z, tileA.x, tileA.y)
        val keyB = TileCache.buildKey(provider, tileB.z, tileB.x, tileB.y)
        TileCache.getOrLoadTileBitmap(app, provider, tileA.z, tileA.x, tileA.y) { bmpA }
        TileCache.getOrLoadTileBitmap(app, provider, tileB.z, tileB.x, tileB.y) { bmpB }

        val loaded = Route3dVideoExporter.loadMapTiles(
            context = app,
            style = MapTileStyle.SATELLITE,
            providerKey = provider,
            coords = listOf(tileA, tileB)
        )

        assertEquals(2, loaded.size)
        assertNotNull(loaded[tileA])
        assertNotNull(loaded[tileB])
        assertFalse(bmpA.isRecycled)
        assertFalse(bmpB.isRecycled)
        assertNotNull(TileCache.getMemoryBitmap(keyA))
        assertNotNull(TileCache.getMemoryBitmap(keyB))

        val manyCoords = (0 until 70).map { i -> Route3dVideoExporter.TileCoord(x = 100 + i, y = 200, z = 15) }
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val capped = Route3dVideoExporter.loadMapTiles(
            context = app,
            style = MapTileStyle.SATELLITE,
            providerKey = provider,
            coords = manyCoords,
            tileLoader = { _, _, tx, _ ->
                attempts.incrementAndGet()
                if (tx % 10 == 0) error("Simulated transient tile failure")
                bmpA
            }
        )
        assertEquals(Route3dVideoExporter.MAX_EXPORT_TILES, attempts.get())
        assertTrue(capped.size <= Route3dVideoExporter.MAX_EXPORT_TILES)
        assertTrue(capped.isNotEmpty())
        assertFalse(bmpA.isRecycled)
    }

    @Test
    fun `renderFrameToCanvas renders 720x1280 Flyover frame with projected km pins and offline fallback without recycling`() {
        val pts = (0..20).map { idx ->
            Pair(-9.97499 + idx * 0.0004, -67.82430 + idx * 0.0003)
        }
        val items = pts.mapIndexed { idx, p ->
            RoutePointItem(
                lat = p.first,
                lon = p.second,
                speed = 3.1f,
                altitude = 150.0 + idx * 2.0,
                phase = "RUN",
                timestamp = idx * 15_000L
            )
        }
        val projection = Route3dVideoExporter.computeProjection(pts, 720f, 1280f)
        val screenPts = Route3dVideoExporter.projectPointsToScreen(pts, projection, 720f, 1280f)
        val timeline = Route3dVideoExporter.buildTimelineFrames(emptyList(), distanceMeters = 5050)
        val pins = Route3dVideoExporter.buildRouteKmPins(pts, screenPts, distanceMeters = 5050)
        val triggerFrames = Route3dVideoExporter.computePinTriggerFrames(timeline, pins)

        assertTrue(projection.visibleTiles.isNotEmpty())
        assertTrue(projection.visibleTiles.size <= Route3dVideoExporter.MAX_EXPORT_TILES)

        val tileBmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(20, 180, 90))
        }
        val tilesMap = projection.visibleTiles.associateWith { tileBmp }

        class RecordingCanvas(bitmap: Bitmap) : Canvas(bitmap) {
            var drawnTileBitmaps = 0
            var drawnGridLines = 0
            var drawnWhitePinPaths = 0
            var drawnEmeraldFinishPaths = 0
            var drawnTexts = mutableListOf<String>()

            override fun drawBitmap(
                bitmap: Bitmap,
                src: android.graphics.Rect?,
                dst: android.graphics.RectF,
                paint: Paint?
            ) {
                drawnTileBitmaps++
                super.drawBitmap(bitmap, src, dst, paint)
            }

            override fun drawLine(
                startX: Float,
                startY: Float,
                stopX: Float,
                stopY: Float,
                paint: Paint
            ) {
                if (paint.color == 0x2200E5FF) {
                    drawnGridLines++
                }
                super.drawLine(startX, startY, stopX, stopY, paint)
            }

            override fun drawPath(path: android.graphics.Path, paint: Paint) {
                if (paint.style == Paint.Style.FILL) {
                    val rgb = paint.color and 0x00FFFFFF
                    if (rgb == 0x00FFFFFF) drawnWhitePinPaths++
                    if (rgb == 0x0000E676) drawnEmeraldFinishPaths++
                }
                super.drawPath(path, paint)
            }

            override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
                drawnTexts.add(text)
                super.drawText(text, x, y, paint)
            }
        }

        // 1. Frame intermediario de transicao (progress = 0.94f): verifica voo + gotas sem excecao
        val transitionBitmap = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        val transitionCanvas = RecordingCanvas(transitionBitmap)
        val transitionIdx = timeline.indexOfFirst { it.progress >= 0.94f }.coerceAtLeast(0)
        Route3dVideoExporter.renderFrameToCanvas(
            canvas = transitionCanvas,
            frameSpec = timeline[transitionIdx],
            effectiveItems = items,
            pts = pts,
            projection = projection,
            cachedTiles = tilesMap,
            sortedPhotos = emptyList(),
            photoBitmaps = emptyMap(),
            sessionTitle = "Movimento UFAC 2026",
            cityStateLabel = "Rio Branco - AC",
            sessionEndTimestampMs = 1764400000000L,
            distanceMeters = 5050,
            avgPaceSecPerKm = 310,
            avgHrBpm = 162,
            hrTimelineList = listOf(150, 160, 168),
            colorByPace = true,
            cameraBearingDeg = -10f,
            sessionDurationSec = 1565,
            precomputedScreenPts = screenPts,
            frameIndex = transitionIdx,
            precomputedKmPins = pins,
            pinTriggerFrames = triggerFrames
        )
        assertTrue(transitionCanvas.drawnWhitePinPaths >= 1)
        assertTrue(transitionCanvas.drawnTexts.contains("RITMO"))
        assertFalse("Tile bitmap compartilhado nao deve ser reciclado na transicao", tileBmp.isRecycled)

        // 2. Frame final no outro panoramico: gotas brancas (1K..4K) + etiqueta verde de chegada (5,05 km)
        val outroIdx = timeline.lastIndex
        val withMapBitmap = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        val mapCanvas = RecordingCanvas(withMapBitmap)
        Route3dVideoExporter.renderFrameToCanvas(
            canvas = mapCanvas,
            frameSpec = timeline[outroIdx],
            effectiveItems = items,
            pts = pts,
            projection = projection,
            cachedTiles = tilesMap,
            sortedPhotos = emptyList(),
            photoBitmaps = emptyMap(),
            sessionTitle = "Movimento UFAC 2026",
            cityStateLabel = "Rio Branco - AC",
            sessionEndTimestampMs = 1764400000000L,
            distanceMeters = 5050,
            avgPaceSecPerKm = 310,
            avgHrBpm = 162,
            hrTimelineList = listOf(150, 160, 168),
            colorByPace = true,
            cameraBearingDeg = 0f,
            sessionDurationSec = 1565,
            precomputedScreenPts = screenPts,
            frameIndex = outroIdx,
            precomputedKmPins = pins,
            pinTriggerFrames = triggerFrames
        )
        assertEquals(tilesMap.size, mapCanvas.drawnTileBitmaps)
        assertEquals(0, mapCanvas.drawnGridLines)
        assertTrue("Gotas brancas de KM devem ser desenhadas via Path", mapCanvas.drawnWhitePinPaths >= 4)
        assertEquals("Etiqueta verde de chegada com ponteiro deve ser desenhada via Path", 1, mapCanvas.drawnEmeraldFinishPaths)
        assertTrue(mapCanvas.drawnTexts.contains("MAX RUN 3D"))
        assertTrue(mapCanvas.drawnTexts.contains("Movimento UFAC 2026"))
        assertTrue(mapCanvas.drawnTexts.contains("1K"))
        assertTrue(mapCanvas.drawnTexts.contains("4K"))
        assertFalse("Formato antigo '1 km' nao deve ser usado nos pinos intermediarios", mapCanvas.drawnTexts.contains("1 km"))
        assertTrue(mapCanvas.drawnTexts.contains("5,05 km"))
        assertFalse("5K deve ser suprimido quando < 150m da chegada", mapCanvas.drawnTexts.contains("5K"))
        // No ultimo frame do outro: 3 metricas pequenas do topo somem (sem RITMO duplicado) e destaque inferior fica visivel
        assertFalse("Metricas pequenas do topo devem sumir no ultimo frame", mapCanvas.drawnTexts.contains("RITMO"))
        assertFalse("ELEVACAO do topo deve sumir no ultimo frame", mapCanvas.drawnTexts.contains("ELEVAÇÃO"))
        assertTrue("Destaque inferior DISTANCIA deve aparecer no ultimo frame", mapCanvas.drawnTexts.contains("DISTÂNCIA"))
        assertTrue("Destaque inferior PACE MEDIO deve aparecer no ultimo frame", mapCanvas.drawnTexts.contains("PACE MÉDIO"))
        assertTrue("Valor final do pace deve aparecer no ultimo frame", mapCanvas.drawnTexts.contains("5:10 /km"))
        assertFalse("Tile bitmap compartilhado nao deve ser reciclado", tileBmp.isRecycled)

        // 3. Frame de voo offline (progress = 0.5f): grade tatica + pinos em gota sem tiles
        val offlineFallbackBitmap = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        val offlineCanvas = RecordingCanvas(offlineFallbackBitmap)
        Route3dVideoExporter.renderFrameToCanvas(
            canvas = offlineCanvas,
            frameSpec = Route3dVideoExporter.ExportTimelineFrame(progress = 0.5f, activePhotoPin = null, popupScale = 0f),
            effectiveItems = items.map { it.copy(altitude = null) },
            pts = pts,
            projection = projection,
            cachedTiles = emptyMap(),
            sortedPhotos = emptyList(),
            photoBitmaps = emptyMap(),
            sessionTitle = "Movimento UFAC 2026",
            cityStateLabel = "Rio Branco - AC",
            sessionEndTimestampMs = 1764400000000L,
            distanceMeters = 5050,
            avgPaceSecPerKm = 310,
            avgHrBpm = 162,
            hrTimelineList = listOf(150, 160, 168),
            colorByPace = false,
            cameraBearingDeg = -25f,
            sessionDurationSec = 1565,
            precomputedScreenPts = screenPts,
            frameIndex = timeline.size / 2,
            precomputedKmPins = pins,
            pinTriggerFrames = triggerFrames
        )
        assertEquals(0, offlineCanvas.drawnTileBitmaps)
        assertTrue(offlineCanvas.drawnGridLines > 0)
        assertTrue(offlineCanvas.drawnTexts.contains("TEMPO"))

        transitionBitmap.recycle()
        withMapBitmap.recycle()
        offlineFallbackBitmap.recycle()
        tileBmp.recycle()
    }
}
