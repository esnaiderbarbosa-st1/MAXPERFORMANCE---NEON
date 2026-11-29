package com.example.utils

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.RoutePointItem
import com.example.ui.components.MapTileStyle
import com.example.ui.components.RunRoutePhotoManager
import com.example.ui.components.RunRoutePhotoPin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Exportador de Video 3D do Percurso (`Route3dVideoExporter`) em formato MP4 vertical (720x1280 @ 30fps)
 * no padrao cinematografico Flyover, pronto para Reels, Stories e Status.
 *
 * Renderiza:
 * - Mapa real (tiles via TileCache + MapTileHelper) com camera 3D inclinada e rotacao suavizada por bearing
 * - Horizonte atmosferico no topo e cabecalho limpo com 3 metricas vivas (Ritmo, Elevacao/Tempo e Distancia)
 * - Tracado neon de alto contraste em 3 camadas e marcador estilo Flyover
 * - Fotos do percurso 100% em pe (corrigidas via EXIF) abrindo em pop-up nos seus respectivos KMs
 * - Fallback tatico em grade ciano quando totalmente offline sem cache.
 */
object Route3dVideoExporter {
    private const val TAG = "Route3dVideoExporter"
    private const val VIDEO_WIDTH = 720
    private const val VIDEO_HEIGHT = 1280
    private const val FPS = 30
    private const val BIT_RATE = 4_500_000
    internal const val MAX_EXPORT_TILES = 49
    private const val MAX_CONCURRENT_TILE_DOWNLOADS = 4
    internal const val BASE_FLY_FRAMES_SHORT = 11 * FPS // 330 frames (11s) ate 5 km
    internal const val MAX_FLY_FRAMES_LONG = 14 * FPS // 420 frames (14s) em corridas longas
    internal const val MAX_SPEED_RAMP_EXTRA_FRAMES = 60 // Teto seguro (+2.0s max) para speed ramp nos KMs
    internal const val MAX_FLY_FRAMES_WITH_RAMP = MAX_FLY_FRAMES_LONG + MAX_SPEED_RAMP_EXTRA_FRAMES // 480 frames (16s)
    internal const val KM_RAMP_MIN_SPEED_SHORT = 0.33f // ~33% da velocidade de cruzeiro no pico do marco
    internal const val KM_RAMP_MIN_SPEED_LONG = 0.58f // Atenuacao suave (~58%) em corridas longas (> 8 KMs)
    internal const val OUTRO_FRAMES = 66 // 2.2s a 30fps (0.5s subida + 1.7s estatico no ultimo frame)
    internal const val OUTRO_TOP_FADEOUT_FRAMES = 12 // ~0.4s fade-out das 3 metricas do topo
    internal const val OUTRO_BOTTOM_RISE_FRAMES = 15 // ~0.5s subida e fade-in do destaque inferior
    internal const val PIN_ANIM_FRAMES = 12 // ~0.4s a 30fps
    internal const val FINISH_KM_SUPPRESSION_METERS = 150

    internal data class ExportTimelineFrame(
        val progress: Float,
        val activePhotoPin: RunRoutePhotoPin?,
        val popupScale: Float,
        val outroFrameIndex: Int = -1
    )

    internal data class OutroOverlayState(
        val topMetricsAlpha: Float,
        val bottomHighlightAlpha: Float,
        val bottomTranslationY: Float,
        val bottomVignetteStrength: Float
    )

    internal data class RouteKmPin(
        val label: String,
        val routeX: Float,
        val routeY: Float,
        val triggerProgress: Float,
        val isFinishPin: Boolean
    )

    internal data class PinAnimationState(
        val visible: Boolean,
        val alpha: Float,
        val riseFraction: Float,
        val scale: Float
    )

    internal data class LiveFlyoverMetrics(
        val paceLabel: String,
        val paceValue: String,
        val middleLabel: String,
        val middleValue: String,
        val distanceLabel: String,
        val distanceValue: String,
        val usesElevation: Boolean
    )

    internal data class HeaderTextLayout(
        val badgeText: String,
        val metaText: String,
        val titleText: String,
        val maxMetaWidth: Float,
        val maxTitleWidth: Float
    )

    internal fun resolveProviderKey(style: MapTileStyle): String =
        if (style == MapTileStyle.SATELLITE) "satellite" else style.name.lowercase(Locale.US)

    suspend fun exportAndShareRoute3dVideo(
        context: Context,
        sessionId: String,
        sessionTitle: String,
        cityStateLabel: String,
        sessionEndTimestampMs: Long,
        distanceMeters: Int,
        avgPaceSecPerKm: Int,
        avgHrBpm: Int,
        hrTimelineList: List<Int>,
        routePoints: List<Pair<Double, Double>>,
        routePointItems: List<RoutePointItem>,
        mapStyle: MapTileStyle = MapTileStyle.SATELLITE,
        colorByPace: Boolean,
        onProgress: (Float) -> Unit,
        providerKey: String = resolveProviderKey(mapStyle),
        sessionDurationSec: Int = 0
    ): Boolean = withContext(Dispatchers.Default) {
        try {
            withContext(Dispatchers.Main) { onProgress(0.02f) }

            val effectiveItems: List<RoutePointItem> = when {
                routePointItems.size >= 2 -> routePointItems
                routePoints.size >= 2 -> routePoints.mapIndexed { idx, pair ->
                    RoutePointItem(
                        lat = pair.first,
                        lon = pair.second,
                        speed = if (avgPaceSecPerKm > 0) (1000f / avgPaceSecPerKm) else 2.85f,
                        phase = "RUN",
                        timestamp = idx * 1000L
                    )
                }
                else -> {
                    val baseLat = routePoints.firstOrNull()?.first ?: -9.97499
                    val baseLon = routePoints.firstOrNull()?.second ?: -67.8243
                    List(60) { i ->
                        val angle = (i.toDouble() / 60.0) * 2.0 * PI
                        RoutePointItem(
                            lat = baseLat + 0.0028 * sin(angle),
                            lon = baseLon + 0.0032 * cos(angle),
                            speed = 2.9f,
                            phase = "RUN",
                            timestamp = i * 1000L
                        )
                    }
                }
            }

            val pts = effectiveItems.map { Pair(it.lat, it.lon) }
            val sortedPhotos = RunRoutePhotoManager.loadPhotosForSession(context, sessionId)
                .sortedBy { it.progress }

            // Pré-carrega fotos do percurso já corrigidas pelo EXIF (100% em pé)
            val photoBitmaps = mutableMapOf<String, Bitmap>()
            var cachedTileBitmaps: Map<TileCoord, Bitmap> = emptyMap()
            var encoder: MediaCodec? = null
            var inputSurface: android.view.Surface? = null
            var muxer: MediaMuxer? = null
            var muxerStarted = false

            val outDir = File(context.cacheDir, "shared_videos").apply { if (!exists()) mkdirs() }
            val outFile = File(outDir, "MAX_RUN_3D_${System.currentTimeMillis()}.mp4")

            try {
                for (pin in sortedPhotos) {
                    RunRoutePhotoManager.decodeUprightBitmap(context, pin.uriString, 600)?.let { bmp ->
                        photoBitmaps[pin.id] = bmp
                    }
                }

                // Projecao Mercator base para o quadro 720x1280 e marcadores de KM para sincronizar speed ramp e pinos
                val mapProjection = computeProjection(pts, VIDEO_WIDTH.toFloat(), VIDEO_HEIGHT.toFloat())
                val precomputedScreenPts = projectPointsToScreen(
                    pts = pts,
                    projection = mapProjection,
                    widthPx = VIDEO_WIDTH.toFloat(),
                    heightPx = VIDEO_HEIGHT.toFloat()
                )
                val routeKmPins = buildRouteKmPins(
                    pts = pts,
                    screenPts = precomputedScreenPts,
                    distanceMeters = distanceMeters
                )
                val intermediateKmProgresses = routeKmPins
                    .filter { !it.isFinishPin }
                    .map { it.triggerProgress }

                // Monta a linha do tempo de quadros (30 fps) com speed ramp suave nos KMs intermediarios + fotos + 66 frames de outro
                val timeline = buildTimelineFrames(
                    sortedPhotos = sortedPhotos,
                    distanceMeters = distanceMeters,
                    kmMilestoneProgresses = intermediateKmProgresses
                )
                val totalFrames = timeline.size.coerceAtLeast(1)
                val pinTriggerFrames = computePinTriggerFrames(timeline, routeKmPins)
                val timelineBearings = precomputeSmoothedTimelineBearings(
                    timeline = timeline,
                    screenPoints = precomputedScreenPts,
                    totalDistanceMeters = distanceMeters
                )
                cachedTileBitmaps = loadMapTiles(
                    context = context,
                    style = mapStyle,
                    providerKey = providerKey,
                    coords = mapProjection.visibleTiles
                )

                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, VIDEO_WIDTH, VIDEO_HEIGHT).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                    setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }

                val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                encoder = codec
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                val surface = codec.createInputSurface()
                inputSurface = surface
                codec.start()

                val mediaMuxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                muxer = mediaMuxer
                val bufferInfo = MediaCodec.BufferInfo()
                var trackIndex = -1

                fun drainEncoder(endOfStream: Boolean) {
                    if (endOfStream) {
                        runCatching { codec.signalEndOfInputStream() }
                    }
                    while (true) {
                        val outIndex = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                        when {
                            outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                                if (!endOfStream) break
                            }
                            outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                if (!muxerStarted) {
                                    trackIndex = mediaMuxer.addTrack(codec.outputFormat)
                                    mediaMuxer.start()
                                    muxerStarted = true
                                }
                            }
                            outIndex >= 0 -> {
                                val encodedData = codec.getOutputBuffer(outIndex)
                                if (encodedData != null) {
                                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                        bufferInfo.size = 0
                                    }
                                    if (bufferInfo.size != 0 && muxerStarted) {
                                        encodedData.position(bufferInfo.offset)
                                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                        mediaMuxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                                    }
                                }
                                codec.releaseOutputBuffer(outIndex, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    break
                                }
                            }
                        }
                    }
                }

                for ((frameIdx, frameSpec) in timeline.withIndex()) {
                    val canvas = surface.lockCanvas(null)
                    try {
                        renderFrameToCanvas(
                            canvas = canvas,
                            frameSpec = frameSpec,
                            effectiveItems = effectiveItems,
                            pts = pts,
                            projection = mapProjection,
                            cachedTiles = cachedTileBitmaps,
                            sortedPhotos = sortedPhotos,
                            photoBitmaps = photoBitmaps,
                            sessionTitle = sessionTitle,
                            cityStateLabel = cityStateLabel,
                            sessionEndTimestampMs = sessionEndTimestampMs,
                            distanceMeters = distanceMeters,
                            avgPaceSecPerKm = avgPaceSecPerKm,
                            avgHrBpm = avgHrBpm,
                            hrTimelineList = hrTimelineList,
                            colorByPace = colorByPace,
                            cameraBearingDeg = timelineBearings.getOrElse(frameIdx) { 0f },
                            sessionDurationSec = sessionDurationSec,
                            precomputedScreenPts = precomputedScreenPts,
                            frameIndex = frameIdx,
                            precomputedKmPins = routeKmPins,
                            pinTriggerFrames = pinTriggerFrames
                        )
                    } finally {
                        surface.unlockCanvasAndPost(canvas)
                    }

                    drainEncoder(endOfStream = false)

                    if (frameIdx % 6 == 0 || frameIdx == totalFrames - 1) {
                        val ratio = ((frameIdx + 1).toFloat() / totalFrames.toFloat()).coerceIn(0.05f, 0.95f)
                        withContext(Dispatchers.Main) { onProgress(ratio) }
                    }
                }

                drainEncoder(endOfStream = true)
            } finally {
                runCatching { encoder?.stop() }
                runCatching { encoder?.release() }
                runCatching { inputSurface?.release() }
                if (muxerStarted) {
                    runCatching { muxer?.stop() }
                }
                runCatching { muxer?.release() }
                photoBitmaps.values.forEach { bmp ->
                    runCatching { if (!bmp.isRecycled) bmp.recycle() }
                }
                // Bitmaps de tiles pertencem ao LruCache compartilhado em TileCache: nunca reciclar aqui.
                cachedTileBitmaps = emptyMap()
            }

            // Salva cópia pública na Galeria (Movies/MAXPERFORMANCE)
            val savedGalleryUri = saveVideoToGallery(context, outFile)

            withContext(Dispatchers.Main) {
                onProgress(1.0f)
                Toast.makeText(
                    context,
                    "Vídeo 3D salvo na Galeria (${AppExportPaths.MOVIES_RELATIVE_PATH})!",
                    Toast.LENGTH_LONG
                ).show()
                shareVideoFile(context, outFile, savedGalleryUri, sessionTitle)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao exportar vídeo 3D do percurso", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    "Não foi possível gerar o vídeo 3D: ${e.localizedMessage ?: "erro interno"}",
                    Toast.LENGTH_LONG
                ).show()
            }
            false
        }
    }

    internal fun computeBaseFlyFrames(distanceMeters: Int): Int {
        if (distanceMeters <= 5_000) return BASE_FLY_FRAMES_SHORT
        val extraKm = ((distanceMeters - 5_000).toFloat() / 16_000f).coerceIn(0f, 1f)
        return (BASE_FLY_FRAMES_SHORT + (MAX_FLY_FRAMES_LONG - BASE_FLY_FRAMES_SHORT) * extraKm)
            .roundToInt()
            .coerceIn(BASE_FLY_FRAMES_SHORT, MAX_FLY_FRAMES_LONG)
    }

    internal fun computeDefaultKmMilestoneProgresses(distanceMeters: Int): List<Float> {
        val safeTotalDistM = distanceMeters.coerceAtLeast(100)
        val rawFullKms = (safeTotalDistM / 1000).coerceIn(0, 42)
        val lastWholeKm = if (rawFullKms >= 1 && (safeTotalDistM - rawFullKms * 1000) < FINISH_KM_SUPPRESSION_METERS) {
            rawFullKms - 1
        } else {
            rawFullKms
        }
        if (lastWholeKm < 1) return emptyList()
        return (1..lastWholeKm).map { km ->
            (km * 1000.0 / safeTotalDistM.toDouble()).toFloat().coerceIn(0.005f, 0.985f)
        }
    }

    internal fun computeKmRampMinSpeed(kmCount: Int): Float {
        if (kmCount <= 0) return 1f
        if (kmCount <= 8) return KM_RAMP_MIN_SPEED_SHORT
        val t = ((kmCount - 8).toFloat() / 6f).coerceIn(0f, 1f)
        return KM_RAMP_MIN_SPEED_SHORT + (KM_RAMP_MIN_SPEED_LONG - KM_RAMP_MIN_SPEED_SHORT) * t
    }

    internal fun computeKmRampSigma(kmCount: Int): Float {
        if (kmCount <= 0) return 0.016f
        val spacing = 1f / (kmCount + 1).toFloat()
        return min(0.016f, spacing * 0.22f).coerceAtLeast(0.0045f)
    }

    internal fun computeKmSpeedFactor(
        progress: Float,
        milestones: List<Float>,
        kmCount: Int = milestones.size
    ): Float {
        if (milestones.isEmpty() || kmCount <= 0) return 1f
        val minSpeed = computeKmRampMinSpeed(kmCount)
        val sigma = computeKmRampSigma(kmCount).toDouble()
        var complement = 1.0
        val p = progress.toDouble()
        for (m in milestones) {
            val d = (p - m.toDouble()) / sigma
            val bump = kotlin.math.exp(-0.5 * d * d)
            complement *= (1.0 - bump)
        }
        val combinedBump = (1.0 - complement).toFloat().coerceIn(0f, 1f)
        return (1f - (1f - minSpeed) * combinedBump).coerceIn(minSpeed, 1f)
    }

    internal fun computeSpeedRampExtraFrames(kmCount: Int): Int {
        if (kmCount <= 0) return 0
        return (kmCount * 10).coerceAtMost(MAX_SPEED_RAMP_EXTRA_FRAMES)
    }

    internal fun buildTimelineFrames(
        sortedPhotos: List<RunRoutePhotoPin>,
        distanceMeters: Int = 5_000,
        kmMilestoneProgresses: List<Float>? = null
    ): List<ExportTimelineFrame> {
        val frames = mutableListOf<ExportTimelineFrame>()
        val rawMilestones = kmMilestoneProgresses ?: computeDefaultKmMilestoneProgresses(distanceMeters)
        val milestones = rawMilestones
            .filter { it.isFinite() && it in 0.005f..0.985f }
            .sorted()

        val baseFlyFrames = computeBaseFlyFrames(distanceMeters)
        val extraRampFrames = computeSpeedRampExtraFrames(milestones.size)
        val totalFlyFrames = (baseFlyFrames + extraRampFrames).coerceAtMost(MAX_FLY_FRAMES_WITH_RAMP)
        val photoPauseFrames = (1.25f * FPS).roundToInt() // 1.25s exibindo cada foto
        val outroFrames = OUTRO_FRAMES // 2.2s (66 frames) no fechamento panoramico

        // Integra dt = dp / v(p) ao longo de [0, 1] para speed ramp continuo, estritamente monotonico e sem estagnacao
        val sampleSteps = 2000
        val cumTime = DoubleArray(sampleSteps + 1)
        if (milestones.isEmpty()) {
            for (k in 0..sampleSteps) {
                cumTime[k] = k.toDouble() / sampleSteps.toDouble()
            }
        } else {
            val dp = 1.0 / sampleSteps.toDouble()
            for (k in 0 until sampleSteps) {
                val pMid = ((k + 0.5) * dp).toFloat()
                val speed = computeKmSpeedFactor(pMid, milestones, milestones.size).toDouble().coerceAtLeast(0.15)
                cumTime[k + 1] = cumTime[k] + (dp / speed)
            }
            val totalTime = cumTime[sampleSteps].coerceAtLeast(1e-9)
            for (k in 0..sampleSteps) {
                cumTime[k] /= totalTime
            }
        }

        fun normalizedTimeAt(progress: Float): Double {
            val clamped = progress.coerceIn(0f, 1f).toDouble()
            val exact = clamped * sampleSteps
            val lo = floor(exact).toInt().coerceIn(0, sampleSteps)
            val hi = (lo + 1).coerceIn(0, sampleSteps)
            val frac = exact - lo
            return cumTime[lo] + (cumTime[hi] - cumTime[lo]) * frac
        }

        fun progressAtNormalizedTime(tNorm: Double): Float {
            val target = tNorm.coerceIn(0.0, 1.0)
            if (target <= 0.0) return 0f
            if (target >= 1.0) return 1f
            var lo = 0
            var hi = sampleSteps
            while (lo + 1 < hi) {
                val mid = (lo + hi) ushr 1
                if (cumTime[mid] <= target) lo = mid else hi = mid
            }
            val span = (cumTime[hi] - cumTime[lo]).coerceAtLeast(1e-12)
            val frac = ((target - cumTime[lo]) / span).coerceIn(0.0, 1.0)
            return ((lo + frac) / sampleSteps.toDouble()).toFloat().coerceIn(0f, 1f)
        }

        var lastProg = 0f
        var hadAnySegment = false
        for (pin in sortedPhotos) {
            val stopProg = pin.progress.coerceIn(0.05f, 0.95f)
            if (stopProg > lastProg + 0.01f) {
                val tStart = normalizedTimeAt(lastProg)
                val tEnd = normalizedTimeAt(stopProg)
                val segFrames = ((tEnd - tStart) * totalFlyFrames).roundToInt().coerceAtLeast(10)
                val startIdx = if (hadAnySegment) 1 else 0
                for (i in startIdx until segFrames) {
                    val frac = i.toDouble() / segFrames.toDouble()
                    val t = tStart + (tEnd - tStart) * frac
                    frames.add(
                        ExportTimelineFrame(
                            progress = progressAtNormalizedTime(t).coerceIn(lastProg, stopProg),
                            activePhotoPin = null,
                            popupScale = 0f
                        )
                    )
                }
                lastProg = stopProg
                hadAnySegment = true
            }
            for (p in 0 until photoPauseFrames) {
                val scale = when {
                    p < 6 -> (p + 1) / 6f
                    p > photoPauseFrames - 6 -> ((photoPauseFrames - p) / 6f).coerceIn(0f, 1f)
                    else -> 1f
                }
                frames.add(
                    ExportTimelineFrame(
                        progress = lastProg,
                        activePhotoPin = pin,
                        popupScale = scale
                    )
                )
            }
            hadAnySegment = true
        }

        if (lastProg < 1f) {
            val tStart = normalizedTimeAt(lastProg)
            val tEnd = 1.0
            val remFrames = ((tEnd - tStart) * totalFlyFrames).roundToInt().coerceAtLeast(15)
            if (!hadAnySegment) {
                val denom = (remFrames - 1).coerceAtLeast(1).toDouble()
                for (i in 0 until remFrames) {
                    val t = i.toDouble() / denom
                    frames.add(
                        ExportTimelineFrame(
                            progress = if (i == remFrames - 1) 1f else progressAtNormalizedTime(t),
                            activePhotoPin = null,
                            popupScale = 0f
                        )
                    )
                }
            } else {
                for (i in 1..remFrames) {
                    val frac = i.toDouble() / remFrames.toDouble()
                    val t = tStart + (tEnd - tStart) * frac
                    frames.add(
                        ExportTimelineFrame(
                            progress = if (i == remFrames) 1f else progressAtNormalizedTime(t).coerceIn(lastProg, 1f),
                            activePhotoPin = null,
                            popupScale = 0f
                        )
                    )
                }
            }
        }

        for (i in 0 until outroFrames) {
            frames.add(
                ExportTimelineFrame(
                    progress = 1f,
                    activePhotoPin = null,
                    popupScale = 0f,
                    outroFrameIndex = i
                )
            )
        }
        return frames
    }

    internal data class TileCoord(val x: Int, val y: Int, val z: Int)
    internal data class ExportProjection(
        val minWorldX: Double,
        val maxWorldX: Double,
        val minWorldY: Double,
        val maxWorldY: Double,
        val zoom: Int,
        val fitScale: Float,
        val visibleTiles: List<TileCoord>
    )

    private fun lonToWorldX(lon: Double, zoom: Int): Double {
        val mapSize = 256.0 * (1 shl zoom)
        return ((lon + 180.0) / 360.0) * mapSize
    }

    private fun latToWorldY(lat: Double, zoom: Int): Double {
        val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
        val rad = clampedLat * PI / 180.0
        val mapSize = 256.0 * (1 shl zoom)
        return (0.5 - ln(tan(PI / 4.0 + rad / 2.0)) / (2.0 * PI)) * mapSize
    }

    internal fun computeProjection(
        points: List<Pair<Double, Double>>,
        widthPx: Float,
        heightPx: Float
    ): ExportProjection {
        val minLat = points.minOf { it.first }
        val maxLat = points.maxOf { it.first }
        val minLon = points.minOf { it.second }
        val maxLon = points.maxOf { it.second }

        var zoom = 17
        while (zoom > 11) {
            val spanX = abs(lonToWorldX(maxLon, zoom) - lonToWorldX(minLon, zoom))
            val spanY = abs(latToWorldY(minLat, zoom) - latToWorldY(maxLat, zoom))
            if (spanX <= widthPx * 0.72f && spanY <= heightPx * 0.56f) break
            zoom--
        }

        val minX = lonToWorldX(minLon, zoom)
        val maxX = lonToWorldX(maxLon, zoom)
        val minY = latToWorldY(maxLat, zoom)
        val maxY = latToWorldY(minLat, zoom)

        val spanX = max(12.0, maxX - minX)
        val spanY = max(12.0, maxY - minY)
        val fitScale = min((widthPx * 0.72) / spanX, (heightPx * 0.54) / spanY).toFloat().coerceIn(0.6f, 6.0f)

        val centerWorldX = (minX + maxX) / 2.0
        val centerWorldY = (minY + maxY) / 2.0
        // Margem radial ampliada para cobrir diagonais durante rotacao 360 graus mantendo teto seguro <= MAX_EXPORT_TILES
        val halfDiagWorld = (hypot(widthPx.toDouble(), heightPx.toDouble()) / (2.0 * fitScale)) * 1.15
        val halfW = max((widthPx / fitScale) * 0.95, halfDiagWorld)
        val halfH = max((heightPx / fitScale) * 0.95, halfDiagWorld)

        val maxTileIdx = (1 shl zoom) - 1
        val startTileX = floor((centerWorldX - halfW) / 256.0).toInt().coerceIn(0, maxTileIdx)
        val endTileX = floor((centerWorldX + halfW) / 256.0).toInt().coerceIn(0, maxTileIdx)
        val startTileY = floor((centerWorldY - halfH) / 256.0).toInt().coerceIn(0, maxTileIdx)
        val endTileY = floor((centerWorldY + halfH) / 256.0).toInt().coerceIn(0, maxTileIdx)

        val candidates = mutableListOf<TileCoord>()
        for (tx in startTileX..endTileX) {
            for (ty in startTileY..endTileY) {
                candidates.add(TileCoord(tx, ty, zoom))
            }
        }
        val centerTileX = centerWorldX / 256.0
        val centerTileY = centerWorldY / 256.0
        val tiles = candidates
            .sortedBy { tc ->
                val dx = (tc.x + 0.5) - centerTileX
                val dy = (tc.y + 0.5) - centerTileY
                dx * dx + dy * dy
            }
            .take(MAX_EXPORT_TILES)

        return ExportProjection(minX, maxX, minY, maxY, zoom, fitScale, tiles)
    }

    internal fun projectPointsToScreen(
        pts: List<Pair<Double, Double>>,
        projection: ExportProjection,
        widthPx: Float,
        heightPx: Float
    ): List<Pair<Float, Float>> {
        val centerWorldX = (projection.minWorldX + projection.maxWorldX) / 2.0
        val centerWorldY = (projection.minWorldY + projection.maxWorldY) / 2.0
        return pts.map { (lat, lon) ->
            val wx = lonToWorldX(lon, projection.zoom)
            val wy = latToWorldY(lat, projection.zoom)
            val sx = (widthPx / 2f) + ((wx - centerWorldX) * projection.fitScale).toFloat()
            val sy = (heightPx / 2f) + ((wy - centerWorldY) * projection.fitScale).toFloat()
            Pair(sx, sy)
        }
    }

    internal fun normalizeAngleDeg(angle: Float): Float {
        var a = angle % 360f
        if (a > 180f) a -= 360f
        if (a <= -180f) a += 360f
        return a
    }

    internal fun shortestAngleDeltaDeg(fromDeg: Float, toDeg: Float): Float =
        normalizeAngleDeg(toDeg - fromDeg)

    internal fun lerpAngleShortestArc(currentDeg: Float, targetDeg: Float, fraction: Float): Float {
        val delta = shortestAngleDeltaDeg(currentDeg, targetDeg)
        return normalizeAngleDeg(currentDeg + delta * fraction.coerceIn(0f, 1f))
    }

    internal fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    internal fun computeLookAheadBearingDeg(
        screenPoints: List<Pair<Float, Float>>,
        progress: Float,
        totalDistanceMeters: Int
    ): Float {
        if (screenPoints.size < 2) return 0f
        val n = screenPoints.size
        val segLengths = FloatArray(n - 1)
        var totalLen = 0f
        for (i in 0 until n - 1) {
            val dx = screenPoints[i + 1].first - screenPoints[i].first
            val dy = screenPoints[i + 1].second - screenPoints[i].second
            val len = hypot(dx, dy)
            segLengths[i] = len
            totalLen += len
        }
        if (totalLen <= 0.001f) return 0f

        fun pointAtFraction(f: Float): Pair<Float, Float> {
            val clamped = f.coerceIn(0f, 1f)
            val target = totalLen * clamped
            var acc = 0f
            for (i in 0 until n - 1) {
                val sl = segLengths[i]
                if (acc + sl >= target && sl > 0.0001f) {
                    val t = ((target - acc) / sl).coerceIn(0f, 1f)
                    return Pair(
                        screenPoints[i].first + (screenPoints[i + 1].first - screenPoints[i].first) * t,
                        screenPoints[i].second + (screenPoints[i + 1].second - screenPoints[i].second) * t
                    )
                }
                acc += sl
            }
            return screenPoints.last()
        }

        val stableProgress = progress.coerceIn(0f, 0.94f)
        val effectiveDistM = totalDistanceMeters.coerceAtLeast(350).toFloat()
        val lookAheadFraction = (35f / effectiveDistM).coerceIn(0.03f, 0.14f)
        val lookBehindFraction = (10f / effectiveDistM).coerceIn(0.01f, 0.04f)

        val pBehind = pointAtFraction((stableProgress - lookBehindFraction).coerceAtLeast(0f))
        val pAhead = pointAtFraction((stableProgress + lookAheadFraction).coerceAtMost(0.99f))
        val vx = pAhead.first - pBehind.first
        val vy = pAhead.second - pBehind.second
        if (hypot(vx, vy) < 1.0f) return 0f

        // Heading onde Norte = 0 graus, Leste = +90 graus; rotacao Z oposta alinha o sentido para cima
        val rawHeadingDeg = Math.toDegrees(atan2(vx.toDouble(), (-vy).toDouble())).toFloat()
        return normalizeAngleDeg(-rawHeadingDeg)
    }

    internal fun precomputeSmoothedTimelineBearings(
        timeline: List<ExportTimelineFrame>,
        screenPoints: List<Pair<Float, Float>>,
        totalDistanceMeters: Int,
        smoothingAlpha: Float = 0.10f
    ): FloatArray {
        val bearings = FloatArray(timeline.size)
        if (timeline.isEmpty() || screenPoints.size < 2) return bearings

        var smoothedFlightBearing = computeLookAheadBearingDeg(
            screenPoints = screenPoints,
            progress = timeline.first().progress,
            totalDistanceMeters = totalDistanceMeters
        )
        var lockedEndBearing: Float? = null

        for (i in timeline.indices) {
            val prog = timeline[i].progress.coerceIn(0f, 1f)
            if (prog < 0.88f) {
                val target = computeLookAheadBearingDeg(screenPoints, prog, totalDistanceMeters)
                smoothedFlightBearing = if (i == 0) {
                    target
                } else {
                    lerpAngleShortestArc(smoothedFlightBearing, target, smoothingAlpha)
                }
                bearings[i] = smoothedFlightBearing
            } else {
                val baseBearing = lockedEndBearing ?: smoothedFlightBearing.also { lockedEndBearing = it }
                val smoothEnd = smoothstep(0.88f, 1.0f, prog)
                bearings[i] = if (prog >= 0.999f) 0f else lerpAngleShortestArc(baseBearing, 0f, smoothEnd)
            }
        }
        return bearings
    }

    internal suspend fun loadMapTiles(
        context: Context,
        style: MapTileStyle,
        providerKey: String = resolveProviderKey(style),
        coords: List<TileCoord>,
        tileLoader: suspend (provider: String, zoom: Int, tileX: Int, tileY: Int) -> Bitmap? = { provider, zoom, tileX, tileY ->
            TileCache.getOrLoadTileBitmap(
                context = context,
                provider = provider,
                zoom = zoom,
                tileX = tileX,
                tileY = tileY
            ) {
                MapTileHelper.fetchTileNetworkOnly(
                    urlTemplate = style.urlTemplate,
                    zoom = zoom,
                    tileX = tileX,
                    tileY = tileY
                )
            }
        }
    ): Map<TileCoord, Bitmap> = withContext(Dispatchers.IO) {
        TileCache.init(context)
        val limitedCoords = coords.take(MAX_EXPORT_TILES)
        val semaphore = Semaphore(MAX_CONCURRENT_TILE_DOWNLOADS)
        val result = ConcurrentHashMap<TileCoord, Bitmap>()
        coroutineScope {
            limitedCoords.map { tc ->
                async {
                    semaphore.withPermit {
                        runCatching {
                            tileLoader(providerKey, tc.z, tc.x, tc.y)
                        }.onFailure { err ->
                            Log.w(TAG, "Falha ao carregar tile ${tc.z}/${tc.x}/${tc.y}: ${err.message}")
                        }.getOrNull()?.let { bmp ->
                            if (!bmp.isRecycled) {
                                result[tc] = bmp
                            }
                        }
                    }
                }
            }.awaitAll()
        }
        result
    }

    internal fun buildHeaderTextLayout(
        canvasWidth: Float,
        cityStateLabel: String,
        sessionTitle: String,
        dateStr: String,
        titlePaint: Paint,
        metaPaint: Paint,
        badgePaint: Paint
    ): HeaderTextLayout {
        val horizontalMargin = 40f
        val minGap = 16f
        val badgeText = "MAX RUN 3D"
        val badgeWidth = badgePaint.measureText(badgeText)
        val maxMetaWidth = (canvasWidth - (horizontalMargin * 2f) - badgeWidth - minGap).coerceAtLeast(0f)
        val maxTitleWidth = (canvasWidth - (horizontalMargin * 2f)).coerceAtLeast(0f)

        val rawMeta = when {
            cityStateLabel.isNotBlank() && dateStr.isNotBlank() -> "$cityStateLabel • $dateStr"
            cityStateLabel.isNotBlank() -> cityStateLabel
            else -> dateStr
        }
        val rawTitle = when {
            sessionTitle.isNotBlank() -> sessionTitle.trim()
            cityStateLabel.isNotBlank() -> cityStateLabel.trim()
            else -> "Corrida Outdoor"
        }

        val ellipsizedMeta = TextUtils.ellipsize(
            rawMeta,
            TextPaint(metaPaint),
            maxMetaWidth,
            TextUtils.TruncateAt.END
        ).toString()
        val ellipsizedTitle = TextUtils.ellipsize(
            rawTitle,
            TextPaint(titlePaint),
            maxTitleWidth,
            TextUtils.TruncateAt.END
        ).toString()

        return HeaderTextLayout(
            badgeText = badgeText,
            metaText = ellipsizedMeta,
            titleText = ellipsizedTitle,
            maxMetaWidth = maxMetaWidth,
            maxTitleWidth = maxTitleWidth
        )
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2.0).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2.0).pow(2.0)
        return 2.0 * r * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
    }

    internal fun formatElapsedTime(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    internal fun computeLiveFlyoverMetrics(
        progress: Float,
        effectiveItems: List<RoutePointItem>,
        distanceMeters: Int,
        avgPaceSecPerKm: Int,
        sessionDurationSec: Int = 0,
        locale: Locale = Locale.forLanguageTag("pt-BR")
    ): LiveFlyoverMetrics {
        val clampedProgress = progress.coerceIn(0f, 1f)
        val safeTotalDistM = distanceMeters.coerceAtLeast(100)
        val liveKm = (safeTotalDistM / 1000f) * clampedProgress

        // Verifica se ha altitude real com variacao > 0 nos pontos GPS da sessao
        val validAltitudes = effectiveItems.mapNotNull { it.altitude?.takeIf { a -> a.isFinite() } }
        val altitudeSpan = if (validAltitudes.size >= 2) {
            (validAltitudes.maxOrNull() ?: 0.0) - (validAltitudes.minOrNull() ?: 0.0)
        } else {
            0.0
        }

        // Acumula ganho positivo de elevacao ponto a ponto (com filtro leve contra jitter sub-metro)
        val cumElevGain = DoubleArray(effectiveItems.size.coerceAtLeast(1))
        var totalElevGain = 0.0
        var lastRefAlt: Double? = null
        for (i in effectiveItems.indices) {
            val alt = effectiveItems[i].altitude?.takeIf { it.isFinite() }
            if (alt != null) {
                val prev = lastRefAlt
                if (prev == null) {
                    lastRefAlt = alt
                } else {
                    val delta = alt - prev
                    if (delta >= 0.4) {
                        totalElevGain += delta
                        lastRefAlt = alt
                    } else if (delta <= -0.4) {
                        lastRefAlt = alt
                    }
                }
            }
            cumElevGain[i] = totalElevGain
        }
        val usesElevation = validAltitudes.size >= 2 && altitudeSpan > 0.5 && totalElevGain > 0.4

        // Calcula duracao total de referencia (timestamps reais -> sessionDurationSec -> distancia * pace)
        val firstTs = effectiveItems.firstOrNull()?.timestamp ?: 0L
        val lastTs = effectiveItems.lastOrNull()?.timestamp ?: 0L
        val tsSpanSec = if (effectiveItems.size >= 2 && lastTs > firstTs) {
            ((lastTs - firstTs) / 1000L).toInt()
        } else {
            0
        }
        val fallbackPace = avgPaceSecPerKm.takeIf { it > 0 } ?: 360
        val totalDurationSec = when {
            sessionDurationSec > 0 -> sessionDurationSec
            tsSpanSec >= 10 -> tsSpanSec
            else -> ((safeTotalDistM / 1000.0) * fallbackPace).roundToInt().coerceAtLeast(1)
        }

        // Interpola posicao fracionaria nos pontos da rota
        val n = effectiveItems.size
        val exactIdx = if (n >= 2) (n - 1) * clampedProgress else 0f
        val iLow = floor(exactIdx).toInt().coerceIn(0, (n - 1).coerceAtLeast(0))
        val iHigh = (iLow + 1).coerceIn(0, (n - 1).coerceAtLeast(0))
        val frac = (exactIdx - iLow).coerceIn(0f, 1f)

        // Tempo decorrido vivo coerente com o progresso
        val liveElapsedSec = if (n >= 2 && tsSpanSec >= 10 && sessionDurationSec <= 0) {
            val tLow = (effectiveItems[iLow].timestamp - firstTs).coerceAtLeast(0L)
            val tHigh = (effectiveItems[iHigh].timestamp - firstTs).coerceAtLeast(tLow)
            val interpMs = tLow + ((tHigh - tLow) * frac).toLong()
            (interpMs / 1000L).toInt().coerceIn(0, totalDurationSec)
        } else {
            (totalDurationSec * clampedProgress).roundToInt().coerceIn(0, totalDurationSec)
        }

        // Ritmo acumulado ate o progresso atual (estavel desde progress=0 e convergente para avgPaceSecPerKm)
        val paceSec = run {
            if (clampedProgress >= 0.99f && avgPaceSecPerKm > 0) {
                avgPaceSecPerKm.coerceIn(150, 960)
            } else {
                var speedSum = 0.0
                var speedCount = 0
                val sampleEnd = iLow.coerceAtLeast(0)
                for (k in 0..sampleEnd) {
                    val sp = effectiveItems.getOrNull(k)?.speed
                    if (sp != null && sp.isFinite() && sp > 0.5f && sp < 10.0f) {
                        speedSum += sp.toDouble()
                        speedCount++
                    }
                }
                val cumulativeSpeedPace = if (speedCount > 0) {
                    (1000.0 / (speedSum / speedCount)).roundToInt().coerceIn(150, 960)
                } else {
                    null
                }

                // Se timestamps e GPS reais estiverem presentes, calcula pace acumulado real (s/km)
                val cumulativeGpsPace = if (n >= 2 && iLow >= 1 && tsSpanSec >= 10) {
                    var accDist = 0.0
                    for (k in 1..iLow) {
                        accDist += haversineMeters(
                            effectiveItems[k - 1].lat,
                            effectiveItems[k - 1].lon,
                            effectiveItems[k].lat,
                            effectiveItems[k].lon
                        )
                    }
                    val dtSec = ((effectiveItems[iLow].timestamp - firstTs) / 1000.0).coerceAtLeast(0.0)
                    if (accDist >= 40.0 && dtSec >= 10.0) {
                        (dtSec / (accDist / 1000.0)).roundToInt().coerceIn(150, 960)
                    } else {
                        null
                    }
                } else {
                    null
                }

                cumulativeGpsPace ?: cumulativeSpeedPace ?: fallbackPace.coerceIn(150, 960)
            }
        }

        val paceStr = String.format(Locale.US, "%d:%02d /km", paceSec / 60, paceSec % 60)
        val distStr = String.format(locale, "%.2f km", liveKm)

        val (middleLabel, middleValue) = if (usesElevation) {
            val gLow = cumElevGain[iLow]
            val gHigh = cumElevGain[iHigh]
            val liveGainM = (gLow + (gHigh - gLow) * frac).roundToInt().coerceAtLeast(0)
            "ELEVAÇÃO" to "$liveGainM m"
        } else {
            "TEMPO" to formatElapsedTime(liveElapsedSec)
        }

        return LiveFlyoverMetrics(
            paceLabel = "RITMO",
            paceValue = paceStr,
            middleLabel = middleLabel,
            middleValue = middleValue,
            distanceLabel = "DISTÂNCIA",
            distanceValue = distStr,
            usesElevation = usesElevation
        )
    }

    internal fun easeOutCubic(t: Float): Float {
        val u = 1f - t.coerceIn(0f, 1f)
        return 1f - u * u * u
    }

    internal fun easeOutBack(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val c1 = 1.4f
        val c3 = c1 + 1f
        val u = x - 1f
        return 1f + c3 * u * u * u + c1 * u * u
    }

    internal fun computeOutroOverlayState(outroFrameIndex: Int): OutroOverlayState {
        if (outroFrameIndex < 0) {
            return OutroOverlayState(
                topMetricsAlpha = 1f,
                bottomHighlightAlpha = 0f,
                bottomTranslationY = 48f,
                bottomVignetteStrength = 0f
            )
        }
        val topFadeT = ((outroFrameIndex + 1).toFloat() / OUTRO_TOP_FADEOUT_FRAMES.toFloat()).coerceIn(0f, 1f)
        val topMetricsAlpha = (1f - easeOutCubic(topFadeT)).coerceIn(0f, 1f)

        val bottomRiseT = ((outroFrameIndex + 1).toFloat() / OUTRO_BOTTOM_RISE_FRAMES.toFloat()).coerceIn(0f, 1f)
        val easedRise = easeOutCubic(bottomRiseT)
        return OutroOverlayState(
            topMetricsAlpha = topMetricsAlpha,
            bottomHighlightAlpha = easedRise,
            bottomTranslationY = 48f * (1f - easedRise),
            bottomVignetteStrength = easedRise
        )
    }

    internal fun buildRouteKmPins(
        pts: List<Pair<Double, Double>>,
        screenPts: List<Pair<Float, Float>>,
        distanceMeters: Int,
        locale: Locale = Locale.forLanguageTag("pt-BR")
    ): List<RouteKmPin> {
        if (screenPts.size < 2 || pts.size != screenPts.size) return emptyList()
        val safeTotalDistM = distanceMeters.coerceAtLeast(100)
        val n = screenPts.size

        // Distancia acumulada real via Haversine (com fallback para distancia 2D na tela se os pontos forem degenerados)
        val cumGeo = DoubleArray(n)
        for (i in 1 until n) {
            cumGeo[i] = cumGeo[i - 1] + haversineMeters(
                pts[i - 1].first, pts[i - 1].second,
                pts[i].first, pts[i].second
            )
        }
        val cumMetric = if (cumGeo.last() >= 1.0) {
            cumGeo
        } else {
            DoubleArray(n).also { arr ->
                for (i in 1 until n) {
                    val dx = (screenPts[i].first - screenPts[i - 1].first).toDouble()
                    val dy = (screenPts[i].second - screenPts[i - 1].second).toDouble()
                    arr[i] = arr[i - 1] + hypot(dx, dy)
                }
            }
        }
        val totalMetric = cumMetric.last()

        fun sampleAtDistanceFraction(fraction: Float): Triple<Float, Float, Float> {
            val clamped = fraction.coerceIn(0f, 1f)
            if (totalMetric <= 0.0001) {
                val exactIdx = (n - 1) * clamped
                val lo = floor(exactIdx).toInt().coerceIn(0, n - 1)
                val hi = (lo + 1).coerceIn(0, n - 1)
                val t = exactIdx - lo
                val rx = screenPts[lo].first + (screenPts[hi].first - screenPts[lo].first) * t
                val ry = screenPts[lo].second + (screenPts[hi].second - screenPts[lo].second) * t
                return Triple(rx, ry, clamped)
            }
            val target = totalMetric * clamped.toDouble()
            for (i in 1 until n) {
                if (cumMetric[i] >= target) {
                    val segLen = (cumMetric[i] - cumMetric[i - 1]).coerceAtLeast(1e-9)
                    val t = ((target - cumMetric[i - 1]) / segLen).toFloat().coerceIn(0f, 1f)
                    val rx = screenPts[i - 1].first + (screenPts[i].first - screenPts[i - 1].first) * t
                    val ry = screenPts[i - 1].second + (screenPts[i].second - screenPts[i - 1].second) * t
                    val triggerProg = (((i - 1) + t) / (n - 1).coerceAtLeast(1).toFloat()).coerceIn(0.005f, 0.995f)
                    return Triple(rx, ry, triggerProg)
                }
            }
            return Triple(screenPts.last().first, screenPts.last().second, 1f)
        }

        val pins = mutableListOf<RouteKmPin>()
        val rawFullKms = (safeTotalDistM / 1000).coerceIn(0, 42)
        val lastWholeKm = if (rawFullKms >= 1 && (safeTotalDistM - rawFullKms * 1000) < FINISH_KM_SUPPRESSION_METERS) {
            rawFullKms - 1
        } else {
            rawFullKms
        }

        for (km in 1..lastWholeKm) {
            val fraction = (km * 1000.0 / safeTotalDistM.toDouble()).toFloat()
            val (rx, ry, triggerProg) = sampleAtDistanceFraction(fraction)
            pins.add(
                RouteKmPin(
                    label = "${km}K",
                    routeX = rx,
                    routeY = ry,
                    triggerProgress = triggerProg,
                    isFinishPin = false
                )
            )
        }

        val finishLabel = String.format(locale, "%.2f km", safeTotalDistM / 1000.0)
        pins.add(
            RouteKmPin(
                label = finishLabel,
                routeX = screenPts.last().first,
                routeY = screenPts.last().second,
                triggerProgress = 1.0f,
                isFinishPin = true
            )
        )
        return pins
    }

    internal fun computePinTriggerFrames(
        timeline: List<ExportTimelineFrame>,
        pins: List<RouteKmPin>
    ): IntArray {
        return IntArray(pins.size) { pIdx ->
            val pin = pins[pIdx]
            val threshold = if (pin.isFinishPin) 0.999f else pin.triggerProgress
            timeline.indexOfFirst { it.progress >= threshold }
        }
    }

    internal fun computePinAnimationState(
        currentFrameIdx: Int,
        triggerFrameIdx: Int,
        animFrames: Int = PIN_ANIM_FRAMES
    ): PinAnimationState {
        if (triggerFrameIdx < 0 || currentFrameIdx < triggerFrameIdx) {
            return PinAnimationState(visible = false, alpha = 0f, riseFraction = 0f, scale = 0f)
        }
        val elapsed = (currentFrameIdx - triggerFrameIdx + 1).coerceAtLeast(1)
        val rawT = (elapsed.toFloat() / animFrames.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        val rise = easeOutBack(rawT)
        val alpha = easeOutCubic((rawT * 1.35f).coerceIn(0f, 1f))
        val scale = 0.72f + 0.28f * easeOutBack(rawT)
        return PinAnimationState(visible = true, alpha = alpha, riseFraction = rise, scale = scale)
    }

    internal fun kmPinTextSize(label: String): Float {
        return when {
            label.length <= 2 -> 18f
            label.length == 3 -> 15f
            else -> 13f
        }
    }

    internal fun buildTeardropPinPath(
        tipX: Float,
        tipY: Float,
        headRadius: Float = 21f,
        totalHeight: Float = 56f
    ): Path {
        val r = headRadius.coerceAtLeast(8f)
        val h = totalHeight.coerceAtLeast(r * 2.2f)
        val centerY = tipY - (h - r)
        val distToCenter = (tipY - centerY).coerceAtLeast(r + 1f)
        val sinAlpha = (r / distToCenter).coerceIn(0f, 0.98f)
        val alphaRad = kotlin.math.asin(sinAlpha.toDouble())
        val cosAlpha = kotlin.math.cos(alphaRad).toFloat()
        val alphaDeg = Math.toDegrees(alphaRad).toFloat()

        val leftTanX = tipX - r * cosAlpha
        val rightTanX = tipX + r * cosAlpha
        val tanY = centerY + r * sinAlpha
        val ctrlY = tipY - (tipY - tanY) * 0.44f
        val ctrlHalfSpread = r * cosAlpha * 0.30f

        val circleRect = RectF(tipX - r, centerY - r, tipX + r, centerY + r)
        return Path().apply {
            moveTo(tipX, tipY)
            quadTo(tipX - ctrlHalfSpread, ctrlY, leftTanX, tanY)
            arcTo(circleRect, 180f - alphaDeg, 180f + 2f * alphaDeg, false)
            quadTo(tipX + ctrlHalfSpread, ctrlY, tipX, tipY)
            close()
        }
    }

    internal fun buildFinishTagPath(
        tipX: Float,
        tipY: Float,
        tagCenterX: Float,
        tagWidth: Float,
        tagHeight: Float = 44f,
        pointerHeight: Float = 12f,
        pointerHalfWidth: Float = 9f,
        cornerRadius: Float = 14f
    ): Path {
        val left = tagCenterX - tagWidth / 2f
        val right = tagCenterX + tagWidth / 2f
        val bottom = tipY - pointerHeight
        val top = bottom - tagHeight
        val r = cornerRadius.coerceAtMost(min(tagWidth / 2f, tagHeight / 2f))
        val minBaseX = left + r + pointerHalfWidth
        val maxBaseX = right - r - pointerHalfWidth
        val baseCenterX = if (minBaseX <= maxBaseX) {
            tipX.coerceIn(minBaseX, maxBaseX)
        } else {
            tagCenterX
        }
        val actualTipX = tipX.coerceIn(left + r * 0.5f, right - r * 0.5f)

        return Path().apply {
            moveTo(left + r, top)
            lineTo(right - r, top)
            arcTo(RectF(right - 2f * r, top, right, top + 2f * r), 270f, 90f, false)
            lineTo(right, bottom - r)
            arcTo(RectF(right - 2f * r, bottom - 2f * r, right, bottom), 0f, 90f, false)
            lineTo(baseCenterX + pointerHalfWidth, bottom)
            lineTo(actualTipX, tipY)
            lineTo(baseCenterX - pointerHalfWidth, bottom)
            lineTo(left + r, bottom)
            arcTo(RectF(left, bottom - 2f * r, left + 2f * r, bottom), 90f, 90f, false)
            lineTo(left, top + r)
            arcTo(RectF(left, top, left + 2f * r, top + 2f * r), 180f, 90f, false)
            close()
        }
    }

    private fun drawProjectedRouteKmPins(
        canvas: Canvas,
        pins: List<RouteKmPin>,
        pinTriggerFrames: IntArray?,
        frameIndex: Int,
        progress: Float,
        endBlend: Float,
        outroBottomHighlightAlpha: Float,
        compositeCameraMatrix: Matrix,
        canvasWidth: Float,
        canvasHeight: Float,
        accentColor: Int
    ) {
        if (pins.isEmpty()) return
        val mapped = FloatArray(2)

        val kmHeadRadius = 21f
        val kmPinTotalHeight = 56f
        val finishTagHeight = 44f
        val finishPointerHeight = 12f
        val finishPointerHalfW = 9f
        val finishCornerRadius = 14f
        val finishEmeraldColor = 0xFF00E676.toInt()

        val kmTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0A1424.toInt()
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val finishTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF06101F.toInt()
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val anchorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        // Desenha primeiro os kms intermediarios e por ultimo a distancia final para manter prioridade visual
        val orderedIndices = pins.indices.sortedBy { if (pins[it].isFinishPin) 1 else 0 }
        for (idx in orderedIndices) {
            val pin = pins[idx]
            val anim = if (frameIndex >= 0 && pinTriggerFrames != null && idx < pinTriggerFrames.size) {
                computePinAnimationState(frameIndex, pinTriggerFrames[idx])
            } else {
                val threshold = if (pin.isFinishPin) 0.999f else pin.triggerProgress
                if (progress < threshold) {
                    PinAnimationState(false, 0f, 0f, 0f)
                } else {
                    val rawT = if (pin.isFinishPin) {
                        1f
                    } else {
                        ((progress - pin.triggerProgress) / 0.035f).coerceIn(0f, 1f)
                    }
                    PinAnimationState(
                        visible = true,
                        alpha = easeOutCubic((rawT * 1.35f).coerceIn(0f, 1f)),
                        riseFraction = easeOutBack(rawT),
                        scale = 0.72f + 0.28f * easeOutBack(rawT)
                    )
                }
            }
            if (!anim.visible || anim.alpha <= 0.01f) continue

            mapped[0] = pin.routeX
            mapped[1] = pin.routeY
            compositeCameraMatrix.mapPoints(mapped)
            val sx = mapped[0]
            val sy = mapped[1]
            if (!sx.isFinite() || !sy.isFinite()) continue

            // Descarta se sair dos limites visiveis do frame
            if (sx < -20f || sx > canvasWidth + 20f || sy > canvasHeight - 16f) continue

            // Fade discreto ao se aproximar da area das metricas no topo (~24% da altura durante voo)
            val topCutoffY = if (endBlend >= 0.85f) canvasHeight * 0.20f else canvasHeight * 0.22f
            val topFullY = if (endBlend >= 0.85f) canvasHeight * 0.24f else canvasHeight * 0.27f
            if (sy < topCutoffY) continue
            val topFade = ((sy - topCutoffY) / (topFullY - topCutoffY)).coerceIn(0f, 1f)

            // Protecao da area inferior do rodape de encerramento (Distancia + Pace Medio) durante o outro
            val bottomFade = if (outroBottomHighlightAlpha > 0.01f) {
                val bottomFullY = canvasHeight - 200f
                val bottomCutoffY = canvasHeight - 155f
                val rawBottomFade = ((bottomCutoffY - sy) / (bottomCutoffY - bottomFullY)).coerceIn(0f, 1f)
                1f - outroBottomHighlightAlpha.coerceIn(0f, 1f) * (1f - rawBottomFade)
            } else {
                1f
            }

            val edgeMargin = 32f
            val leftFade = ((sx + 12f) / (edgeMargin + 12f)).coerceIn(0f, 1f)
            val rightFade = ((canvasWidth - sx + 12f) / (edgeMargin + 12f)).coerceIn(0f, 1f)
            val combinedAlpha = (anim.alpha * topFade * bottomFade * min(leftFade, rightFade)).coerceIn(0f, 1f)
            if (combinedAlpha <= 0.02f) continue

            val alphaInt = (combinedAlpha * 255f).roundToInt().coerceIn(0, 255)
            val isFinish = pin.isFinishPin

            // 1. Ponto ancora sutil sobre a rota exatamente na ponta do pino
            anchorPaint.color = Color.argb((alphaInt * 0.45f).roundToInt(), 0, 0, 0)
            canvas.drawCircle(sx, sy, if (isFinish) 5.5f else 4.2f, anchorPaint)
            anchorPaint.color = Color.argb(alphaInt, 255, 255, 255)
            canvas.drawCircle(sx, sy, if (isFinish) 3.8f else 2.8f, anchorPaint)
            val dotTint = if (isFinish) finishEmeraldColor else accentColor
            anchorPaint.color = Color.argb(
                alphaInt,
                Color.red(dotTint),
                Color.green(dotTint),
                Color.blue(dotTint)
            )
            canvas.drawCircle(sx, sy, if (isFinish) 2.4f else 1.7f, anchorPaint)

            // 2. Animacao de entrada subindo ancorada na ponta inferior (sx, sy)
            val riseOffsetY = (1f - anim.riseFraction.coerceIn(0f, 1.15f)) * 18f
            canvas.save()
            canvas.translate(0f, riseOffsetY)
            canvas.scale(anim.scale, anim.scale, sx, sy)

            if (isFinish) {
                // Etiqueta de chegada: balao arredondado ~30% maior + ponteiro triangular inferior tocando (sx, sy)
                val textWidth = finishTextPaint.measureText(pin.label)
                val hPad = 18f
                val tagW = (textWidth + hPad * 2f).coerceAtLeast(94f)
                val tagCenterX = sx.coerceIn(16f + tagW / 2f, canvasWidth - 16f - tagW / 2f)
                val tagPath = buildFinishTagPath(
                    tipX = sx,
                    tipY = sy - 1f,
                    tagCenterX = tagCenterX,
                    tagWidth = tagW,
                    tagHeight = finishTagHeight,
                    pointerHeight = finishPointerHeight,
                    pointerHalfWidth = finishPointerHalfW,
                    cornerRadius = finishCornerRadius
                )

                // Sombra suave sob a etiqueta
                canvas.save()
                canvas.translate(0f, 3f)
                shadowPaint.color = Color.argb((alphaInt * 0.45f).roundToInt(), 0x06, 0x10, 0x1F)
                canvas.drawPath(tagPath, shadowPaint)
                canvas.restore()

                // Preenchimento verde-esmeralda neon da rota
                fillPaint.color = Color.argb(
                    alphaInt,
                    Color.red(finishEmeraldColor),
                    Color.green(finishEmeraldColor),
                    Color.blue(finishEmeraldColor)
                )
                canvas.drawPath(tagPath, fillPaint)

                // Contorno fino sutil para separacao em qualquer fundo de mapa
                strokePaint.strokeWidth = 1.8f
                strokePaint.color = Color.argb((alphaInt * 0.35f).roundToInt(), 0x06, 0x10, 0x1F)
                canvas.drawPath(tagPath, strokePaint)

                // Texto escuro negrito de alto contraste centralizado no corpo da etiqueta
                finishTextPaint.color = Color.argb(alphaInt, 0x06, 0x10, 0x1F)
                val bodyCenterY = (sy - 1f) - finishPointerHeight - (finishTagHeight / 2f)
                val textBaseline = bodyCenterY - (finishTextPaint.descent() + finishTextPaint.ascent()) / 2f
                canvas.drawText(pin.label, tagCenterX, textBaseline, finishTextPaint)
            } else {
                // Pino de KM intermediario: gota invertida estilo Maps (~30% maior), branco solido + texto compacto (1K, 2K...)
                val pinTipX = sx.coerceIn(16f + kmHeadRadius, canvasWidth - 16f - kmHeadRadius)
                val teardropPath = buildTeardropPinPath(
                    tipX = pinTipX,
                    tipY = sy - 1f,
                    headRadius = kmHeadRadius,
                    totalHeight = kmPinTotalHeight
                )

                // Sombra sutil sob a gota
                canvas.save()
                canvas.translate(0f, 2.5f)
                shadowPaint.color = Color.argb((alphaInt * 0.42f).roundToInt(), 0x06, 0x10, 0x1F)
                canvas.drawPath(teardropPath, shadowPaint)
                canvas.restore()

                // Preenchimento branco solido
                fillPaint.color = Color.argb(alphaInt, 255, 255, 255)
                canvas.drawPath(teardropPath, fillPaint)

                // Contorno escuro fino (#4006101F) para nitidez sobre tiles claros e escuros
                strokePaint.strokeWidth = 1.5f
                strokePaint.color = Color.argb((alphaInt * (0x40 / 255f)).roundToInt(), 0x06, 0x10, 0x1F)
                canvas.drawPath(teardropPath, strokePaint)

                // Texto interno compacto (1K, 2K, 10K...) centralizado no circulo superior da gota
                kmTextPaint.textSize = kmPinTextSize(pin.label)
                kmTextPaint.color = Color.argb(alphaInt, 0x0A, 0x14, 0x24)
                val headCenterY = (sy - 1f) - (kmPinTotalHeight - kmHeadRadius)
                val textBaseline = headCenterY - (kmTextPaint.descent() + kmTextPaint.ascent()) / 2f
                canvas.drawText(pin.label, pinTipX, textBaseline, kmTextPaint)
            }

            canvas.restore()
        }
    }

    internal fun renderFrameToCanvas(
        canvas: Canvas,
        frameSpec: ExportTimelineFrame,
        effectiveItems: List<RoutePointItem>,
        pts: List<Pair<Double, Double>>,
        projection: ExportProjection,
        cachedTiles: Map<TileCoord, Bitmap>,
        sortedPhotos: List<RunRoutePhotoPin>,
        photoBitmaps: Map<String, Bitmap>,
        sessionTitle: String,
        cityStateLabel: String,
        sessionEndTimestampMs: Long,
        distanceMeters: Int,
        avgPaceSecPerKm: Int,
        avgHrBpm: Int,
        hrTimelineList: List<Int>,
        colorByPace: Boolean,
        cameraBearingDeg: Float = 0f,
        sessionDurationSec: Int = 0,
        precomputedScreenPts: List<Pair<Float, Float>>? = null,
        frameIndex: Int = -1,
        precomputedKmPins: List<RouteKmPin>? = null,
        pinTriggerFrames: IntArray? = null
    ) {
        val w = VIDEO_WIDTH.toFloat()
        val h = VIDEO_HEIGHT.toFloat()
        val progress = frameSpec.progress.coerceIn(0f, 1f)
        val ptBr = Locale.forLanguageTag("pt-BR")

        // 1. Fundo escuro profundo com gradiente atmosferico
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(0xFF06101F.toInt(), 0xFF0B1526.toInt(), 0xFF06101F.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Converte pontos GPS para coordenadas de tela base
        val centerWorldX = (projection.minWorldX + projection.maxWorldX) / 2.0
        val centerWorldY = (projection.minWorldY + projection.maxWorldY) / 2.0
        val screenPts = precomputedScreenPts ?: projectPointsToScreen(pts, projection, w, h)

        // Posicao atual da ponta ativa
        val exactIdx = (screenPts.size - 1) * progress
        val iLow = floor(exactIdx).toInt().coerceIn(0, (screenPts.size - 1).coerceAtLeast(0))
        val iHigh = (iLow + 1).coerceIn(0, (screenPts.size - 1).coerceAtLeast(0))
        val frac = exactIdx - iLow
        val headX = screenPts[iLow].first + (screenPts[iHigh].first - screenPts[iLow].first) * frac
        val headY = screenPts[iLow].second + (screenPts[iHigh].second - screenPts[iLow].second) * frac

        // Camera 3D Flyover com inclinacao ~50 graus, rotacao Z suavizada por bearing e transicao smoothstep para Norte
        val endBlend = smoothstep(0.88f, 1.0f, progress)
        val cineScale = 2.10f * (1f - endBlend) + 1.0f * endBlend
        val pitchDeg = 50f * (1f - endBlend)
        val effectiveRotationZ = if (progress >= 0.999f) 0f else cameraBearingDeg
        val focusX = headX * (1f - endBlend) + (w / 2f) * endBlend
        val focusY = headY * (1f - endBlend) + (h / 2f) * endBlend
        val targetScreenX = w / 2f
        val targetScreenY = (h * 0.58f) * (1f - endBlend) + (h * 0.50f) * endBlend

        canvas.save()
        val camera3d = Camera()
        val matrix3d = Matrix()
        camera3d.save()
        camera3d.setLocation(0f, 0f, -14f)
        camera3d.rotateX(pitchDeg)
        camera3d.getMatrix(matrix3d)
        camera3d.restore()
        val pivotY = h * 0.56f
        matrix3d.preTranslate(-w / 2f, -pivotY)
        matrix3d.postTranslate(w / 2f, pivotY)

        // Matriz composta unica compartilhada entre o mapa 3D e a projecao 2D dos marcadores de KM
        val compositeCameraMatrix = Matrix().apply {
            set(matrix3d)
            preTranslate(targetScreenX, targetScreenY)
            preScale(cineScale, cineScale)
            if (abs(effectiveRotationZ) > 0.01f) {
                preRotate(effectiveRotationZ)
            }
            preTranslate(-focusX, -focusY)
        }
        canvas.concat(compositeCameraMatrix)

        // 2. Desenha tiles reais (se disponiveis) com pelicula escura sutil, ou grade tatica offline como fallback
        if (cachedTiles.isNotEmpty()) {
            val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 255
            }
            for ((tc, bmp) in cachedTiles) {
                if (bmp.isRecycled) continue
                val tileWorldX = tc.x * 256.0
                val tileWorldY = tc.y * 256.0
                val left = (w / 2f) + ((tileWorldX - centerWorldX) * projection.fitScale).toFloat()
                val top = (h / 2f) + ((tileWorldY - centerWorldY) * projection.fitScale).toFloat()
                val sizePx = (256.0 * projection.fitScale).toFloat()
                canvas.drawBitmap(bmp, null, RectF(left, top, left + sizePx + 0.8f, top + sizePx + 0.8f), tilePaint)
            }
            val mapScrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x2E050912
                style = Paint.Style.FILL
            }
            canvas.drawRect(-w * 2f, -h * 2f, w * 3f, h * 3f, mapScrimPaint)
        } else {
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x2200E5FF
                strokeWidth = 1.2f
                style = Paint.Style.STROKE
            }
            val step = 90f
            var gx = -w * 2f
            while (gx <= w * 3f) {
                canvas.drawLine(gx, -h * 2f, gx, h * 3f, gridPaint)
                gx += step
            }
            var gy = -h * 2f
            while (gy <= h * 3f) {
                canvas.drawLine(-w * 2f, gy, w * 3f, gy, gridPaint)
                gy += step
            }
        }

        // 3. Tracado completo sutil de referencia + tracado percorrido de alto contraste em 3 camadas
        if (screenPts.size >= 2) {
            val invScale = 1f / cineScale.coerceAtLeast(1f)
            val accentColor = if (colorByPace) 0xFF00E676.toInt() else 0xFF00E5FF.toInt()
            val accentGlowColor = if (colorByPace) 0x6600E676 else 0x6600E5FF

            val fullPath = Path().apply {
                moveTo(screenPts[0].first, screenPts[0].second)
                for (k in 1 until screenPts.size) {
                    lineTo(screenPts[k].first, screenPts[k].second)
                }
            }
            val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x24FFFFFF
                strokeWidth = 4.0f * invScale
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(fullPath, ghostPaint)

            val activePath = Path().apply {
                moveTo(screenPts[0].first, screenPts[0].second)
                for (k in 1..iLow) {
                    lineTo(screenPts[k].first, screenPts[k].second)
                }
                lineTo(headX, headY)
            }

            // Camada 1: Contorno externo escuro para separar o traco do satelite
            val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCC000000.toInt()
                strokeWidth = 17.5f * invScale
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            // Camada 2: Brilho neon suave
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentGlowColor
                strokeWidth = 12.0f * invScale
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            // Camada 3: Nucleo vibrante nitido
            val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                strokeWidth = 6.8f * invScale
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(activePath, casingPaint)
            canvas.drawPath(activePath, glowPaint)
            canvas.drawPath(activePath, corePaint)

            val mScale = (1f / cineScale).coerceIn(0.48f, 1.0f)

            // Marcador de Largada
            val startPt = screenPts.first()
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            dotPaint.color = 0xAA000000.toInt()
            canvas.drawCircle(startPt.first, startPt.second, 11.5f * mScale, dotPaint)
            dotPaint.color = Color.WHITE
            canvas.drawCircle(startPt.first, startPt.second, 9.5f * mScale, dotPaint)
            dotPaint.color = 0xFF00E676.toInt()
            canvas.drawCircle(startPt.first, startPt.second, 6.5f * mScale, dotPaint)

            // Pins de Fotos no mapa
            for (pin in sortedPhotos) {
                val idxPin = ((screenPts.size - 1) * pin.progress).roundToInt().coerceIn(0, screenPts.lastIndex)
                val pp = screenPts[idxPin]
                dotPaint.color = 0x66F59E0B
                canvas.drawCircle(pp.first, pp.second, 18f * mScale, dotPaint)
                dotPaint.color = Color.WHITE
                canvas.drawCircle(pp.first, pp.second, 11f * mScale, dotPaint)
                dotPaint.color = 0xFFF59E0B.toInt()
                canvas.drawCircle(pp.first, pp.second, 8.5f * mScale, dotPaint)
            }

            // Marcador da ponta do corredor estilo Flyover: halo suave + anel externo branco + nucleo de acento
            dotPaint.color = if (colorByPace) 0x4400E676 else 0x4400E5FF
            canvas.drawCircle(headX, headY, 27f * mScale, dotPaint)
            dotPaint.color = 0x99000000.toInt()
            canvas.drawCircle(headX, headY, 14.5f * mScale, dotPaint)
            dotPaint.color = Color.WHITE
            canvas.drawCircle(headX, headY, 12.5f * mScale, dotPaint)
            dotPaint.color = accentColor
            canvas.drawCircle(headX, headY, 7.5f * mScale, dotPaint)
        }

        canvas.restore()

        // ==================== MARCADORES ANIMADOS DE KM + DISTANCIA FINAL EM 2D NITIDO ====================
        val outroState = computeOutroOverlayState(frameSpec.outroFrameIndex)
        val accentColor2d = if (colorByPace) 0xFF00E676.toInt() else 0xFF00E5FF.toInt()
        val kmPins = precomputedKmPins ?: buildRouteKmPins(pts, screenPts, distanceMeters, ptBr)
        drawProjectedRouteKmPins(
            canvas = canvas,
            pins = kmPins,
            pinTriggerFrames = pinTriggerFrames,
            frameIndex = frameIndex,
            progress = progress,
            endBlend = endBlend,
            outroBottomHighlightAlpha = outroState.bottomHighlightAlpha,
            compositeCameraMatrix = compositeCameraMatrix,
            canvasWidth = w,
            canvasHeight = h,
            accentColor = accentColor2d
        )

        // ==================== OVERLAYS 2D FLYOVER (HORIZONTE ATMOSFERICO, 3 METRICAS E ENCERRAMENTO) ====================

        // 1. Horizonte atmosferico suave no topo (0% ate ~34% da altura)
        val topGradientHeight = h * 0.34f
        val topAtmospherePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, topGradientHeight,
                intArrayOf(
                    0xFF06101F.toInt(),
                    0xF2081426.toInt(),
                    0x990A1628.toInt(),
                    0x330A1628,
                    0x000A1628
                ),
                floatArrayOf(0f, 0.38f, 0.68f, 0.86f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, topGradientHeight, topAtmospherePaint)

        // Vinheta sutil na borda inferior durante o voo + reforco suave no terco inferior durante o outro
        val bottomVignetteTop = h * 0.88f
        val bottomVignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, bottomVignetteTop, 0f, h,
                intArrayOf(0x0006101F, 0x8006101F.toInt()),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, bottomVignetteTop, w, h, bottomVignettePaint)

        if (outroState.bottomVignetteStrength > 0.01f) {
            val s = outroState.bottomVignetteStrength.coerceIn(0f, 1f)
            val outroVignetteTop = h * 0.66f
            val outroVignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, outroVignetteTop, 0f, h,
                    intArrayOf(
                        Color.argb(0, 0x06, 0x10, 0x1F),
                        Color.argb((s * 0x5E).roundToInt(), 0x06, 0x10, 0x1F),
                        Color.argb((s * 0xCF).roundToInt(), 0x06, 0x10, 0x1F),
                        Color.argb((s * 0xF5).roundToInt(), 0x06, 0x10, 0x1F)
                    ),
                    floatArrayOf(0f, 0.34f, 0.70f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, outroVignetteTop, w, h, outroVignettePaint)
        }

        // 2. Cabecalho limpo sobre o horizonte (Linha 1: Selo + Data/Local | Linha 2: Titulo | Linha 3: 3 Metricas)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF00E5FF.toInt()
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            textAlign = Paint.Align.LEFT
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB8C7DC.toInt()
            textSize = 17f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }

        val dateFmt = SimpleDateFormat("dd MMM yyyy • HH:mm", ptBr)
        val shortDateStr = dateFmt.format(Date(sessionEndTimestampMs))
        val headerLayout = buildHeaderTextLayout(
            canvasWidth = w,
            cityStateLabel = cityStateLabel,
            sessionTitle = sessionTitle,
            dateStr = shortDateStr,
            titlePaint = titlePaint,
            metaPaint = metaPaint,
            badgePaint = badgePaint
        )

        val horizontalMargin = 40f
        // Linha 1: Selo MAX RUN 3D (esquerda) + Local e Data (direita) - sempre visiveis
        canvas.drawText(headerLayout.badgeText, horizontalMargin, 82f, badgePaint)
        canvas.drawText(headerLayout.metaText, w - horizontalMargin, 82f, metaPaint)

        // Linha 2: Titulo da corrida - sempre visivel
        canvas.drawText(headerLayout.titleText, horizontalMargin, 128f, titlePaint)

        val metrics = computeLiveFlyoverMetrics(
            progress = progress,
            effectiveItems = effectiveItems,
            distanceMeters = distanceMeters,
            avgPaceSecPerKm = avgPaceSecPerKm,
            sessionDurationSec = sessionDurationSec,
            locale = ptBr
        )

        val contentWidth = w - (horizontalMargin * 2f)

        // Linha 3: 3 Colunas limpas de metricas vivas no topo (fade-out suave ao entrar no outro)
        if (outroState.topMetricsAlpha > 0.01f) {
            val topAlphaFactor = outroState.topMetricsAlpha.coerceIn(0f, 1f)
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((topAlphaFactor * 0x26).roundToInt(), 255, 255, 255)
                strokeWidth = 1.5f
            }
            canvas.drawLine(horizontalMargin, 148f, w - horizontalMargin, 148f, dividerPaint)

            val metricLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((topAlphaFactor * 0xA6).roundToInt(), 0xCB, 0xD5, 0xE1)
                textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.08f
            }
            val metricValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((topAlphaFactor * 255f).roundToInt(), 255, 255, 255)
                textSize = 30f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }

            val colWidth = contentWidth / 3f
            val maxColValueWidth = (colWidth - 14f).coerceAtLeast(40f)
            val col1X = horizontalMargin + colWidth * 0.5f
            val col2X = horizontalMargin + colWidth * 1.5f
            val col3X = horizontalMargin + colWidth * 2.5f
            val labelY = 180f
            val valueY = 220f

            val paceText = TextUtils.ellipsize(metrics.paceValue, TextPaint(metricValuePaint), maxColValueWidth, TextUtils.TruncateAt.END).toString()
            val middleText = TextUtils.ellipsize(metrics.middleValue, TextPaint(metricValuePaint), maxColValueWidth, TextUtils.TruncateAt.END).toString()
            val distText = TextUtils.ellipsize(metrics.distanceValue, TextPaint(metricValuePaint), maxColValueWidth, TextUtils.TruncateAt.END).toString()

            canvas.drawText(metrics.paceLabel, col1X, labelY, metricLabelPaint)
            canvas.drawText(paceText, col1X, valueY, metricValuePaint)

            canvas.drawText(metrics.middleLabel, col2X, labelY, metricLabelPaint)
            canvas.drawText(middleText, col2X, valueY, metricValuePaint)

            canvas.drawText(metrics.distanceLabel, col3X, labelY, metricLabelPaint)
            canvas.drawText(distText, col3X, valueY, metricValuePaint)
        }

        // 2b. Destaque final de Distancia e Pace Medio subindo no rodape durante o outro (estatico ate o ultimo frame)
        if (outroState.bottomHighlightAlpha > 0.01f) {
            val finalMetrics = computeLiveFlyoverMetrics(
                progress = 1f,
                effectiveItems = effectiveItems,
                distanceMeters = distanceMeters,
                avgPaceSecPerKm = avgPaceSecPerKm,
                sessionDurationSec = sessionDurationSec,
                locale = ptBr
            )
            val bAlpha = outroState.bottomHighlightAlpha.coerceIn(0f, 1f)
            val alphaInt = (bAlpha * 255f).roundToInt().coerceIn(0, 255)

            val footerLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((bAlpha * 0xB8).roundToInt(), 0xCB, 0xD5, 0xE1)
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.10f
            }
            val footerDistancePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(
                    alphaInt,
                    Color.red(accentColor2d),
                    Color.green(accentColor2d),
                    Color.blue(accentColor2d)
                )
                textSize = 44f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(8f, 0f, 2f, Color.argb((bAlpha * 140f).roundToInt(), 0, 0, 0))
            }
            val footerPacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alphaInt, 255, 255, 255)
                textSize = 44f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(8f, 0f, 2f, Color.argb((bAlpha * 140f).roundToInt(), 0, 0, 0))
            }
            val footerDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((bAlpha * 0x44).roundToInt(), 255, 255, 255)
                strokeWidth = 1.8f
            }

            val halfColWidth = contentWidth / 2f
            val maxFooterValWidth = (halfColWidth - 28f).coerceAtLeast(80f)
            val leftColX = horizontalMargin + halfColWidth * 0.5f
            val rightColX = horizontalMargin + halfColWidth * 1.5f
            val centerX = w / 2f
            val footerLabelY = h - 146f
            val footerValueY = h - 92f

            val finalDistText = TextUtils.ellipsize(
                finalMetrics.distanceValue,
                TextPaint(footerDistancePaint),
                maxFooterValWidth,
                TextUtils.TruncateAt.END
            ).toString()
            val finalPaceText = TextUtils.ellipsize(
                finalMetrics.paceValue,
                TextPaint(footerPacePaint),
                maxFooterValWidth,
                TextUtils.TruncateAt.END
            ).toString()

            canvas.save()
            canvas.translate(0f, outroState.bottomTranslationY)
            canvas.drawText("DISTÂNCIA", leftColX, footerLabelY, footerLabelPaint)
            canvas.drawText(finalDistText, leftColX, footerValueY, footerDistancePaint)

            canvas.drawLine(centerX, footerLabelY - 12f, centerX, footerValueY + 8f, footerDividerPaint)

            canvas.drawText("PACE MÉDIO", rightColX, footerLabelY, footerLabelPaint)
            canvas.drawText(finalPaceText, rightColX, footerValueY, footerPacePaint)
            canvas.restore()
        }

        // 3. Pop-up de Foto Georreferenciada (100% em pe via EXIF) quando o voo passa pelo pin
        val activePin = frameSpec.activePhotoPin
        if (activePin != null && frameSpec.popupScale > 0.05f) {
            val bmp = photoBitmaps[activePin.id]
            if (bmp != null && !bmp.isRecycled) {
                canvas.save()
                val cx = w / 2f
                val cy = h * 0.54f
                canvas.scale(frameSpec.popupScale, frameSpec.popupScale, cx, cy)

                val cardW = 390f
                val cardH = 460f
                val pRect = RectF(cx - cardW / 2f, cy - cardH / 2f, cx + cardW / 2f, cy + cardH / 2f)
                val popupBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xF50D1117.toInt()
                    style = Paint.Style.FILL
                }
                val popupBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFF59E0B.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 3.5f
                }
                canvas.drawRoundRect(pRect, 32f, 32f, popupBg)
                canvas.drawRoundRect(pRect, 32f, 32f, popupBorder)

                val pinHeader = String.format(ptBr, "Km %.1f • %s", activePin.distanceKmAtPoint, activePin.paceLabelAtPoint)
                val pinTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 22f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(pinHeader, cx, pRect.top + 44f, pinTitlePaint)

                // Desenha a foto com Center-Crop dentro do quadro
                val imgRect = RectF(pRect.left + 22f, pRect.top + 64f, pRect.right - 22f, pRect.bottom - 22f)
                val saveClip = canvas.save()
                val clipPath = Path().apply { addRoundRect(imgRect, 22f, 22f, Path.Direction.CW) }
                canvas.clipPath(clipPath)

                val scale = max(imgRect.width() / bmp.width.toFloat(), imgRect.height() / bmp.height.toFloat())
                val dw = bmp.width * scale
                val dh = bmp.height * scale
                val dx = imgRect.centerX() - dw / 2f
                val dy = imgRect.centerY() - dh / 2f
                canvas.drawBitmap(bmp, null, RectF(dx, dy, dx + dw, dy + dh), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                canvas.restoreToCount(saveClip)

                canvas.restore()
            }
        }
    }

    private fun saveVideoToGallery(context: Context, videoFile: File): Uri? {
        return runCatching {
            val fileName = "MAX_RUN_3D_${System.currentTimeMillis()}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, AppExportPaths.MOVIES_RELATIVE_PATH)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(videoFile).use { input ->
                    input.copyTo(out)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.getOrNull()
    }

    private fun shareVideoFile(
        context: Context,
        videoFile: File,
        galleryUri: Uri?,
        sessionTitle: String
    ) {
        runCatching {
            val shareUri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", videoFile)
            }.getOrNull() ?: galleryUri ?: return

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    if (sessionTitle.isNotBlank()) "MAX RUN 3D • $sessionTitle" else "MAX RUN 3D • Replay do Percurso"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Compartilhar Vídeo 3D do Percurso").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
