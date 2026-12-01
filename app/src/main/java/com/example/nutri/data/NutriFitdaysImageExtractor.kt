package com.example.nutri.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Extrator opcional de prints do app Fitdays (balanca 8 eletrodos) via gemini-2.5-flash.
 * - Usa exclusivamente a chave ja existente em BuildConfig (sem alterar build.gradle.kts).
 * - Se estiver offline, sem chave valida ou se a extracao falhar, retorna fallback silencioso
 *   para o formulario de lancamento manual com aviso discreto.
 */
object NutriFitdaysImageExtractor {

    data class ExtractedFitdaysDraft(
        val dateKey: String? = null,
        val weightKg: Double? = null,
        val bodyFatPercent: Double? = null,
        val muscleMassKg: Double? = null,
        val visceralFat: Double? = null,
        val bodyWaterPercent: Double? = null,
        val segmentalNotes: String = ""
    )

    data class ExtractionOutcome(
        val draft: ExtractedFitdaysDraft? = null,
        val usedAi: Boolean = false,
        val notice: String? = null
    )

    private data class GeminiBioJson(
        val dateKey: String? = null,
        val weightKg: Double? = null,
        val bodyFatPercent: Double? = null,
        val muscleMassKg: Double? = null,
        val visceralFat: Double? = null,
        val bodyWaterPercent: Double? = null,
        val segmentalNotes: String? = null
    )

    suspend fun extractFromImageUri(
        context: Context,
        imageUri: Uri
    ): ExtractionOutcome {
        val apiKey = runCatching { BuildConfig.GEMINI_API_KEY_1 }.getOrDefault("")
        if (apiKey.isBlank() || apiKey.contains("MY_GEMINI") || apiKey.contains("placeholder")) {
            return ExtractionOutcome(
                draft = null,
                usedAi = false,
                notice = "Leitura automatica por IA indisponivel no momento. Preencha os dados manualmente."
            )
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val jpegBytes = decodeAndCompressImage(context, imageUri)
                    ?: return@withContext ExtractionOutcome(
                        draft = null,
                        usedAi = false,
                        notice = "Nao foi possivel ler a imagem selecionada. Preencha manualmente."
                    )

                val base64Image = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                val parsed = callGeminiVision(apiKey, base64Image)
                if (parsed != null && (parsed.weightKg != null || parsed.bodyFatPercent != null || parsed.muscleMassKg != null)) {
                    ExtractionOutcome(
                        draft = parsed,
                        usedAi = true,
                        notice = "Valores lidos do print Fitdays via IA. Revise todos os campos antes de salvar."
                    )
                } else {
                    ExtractionOutcome(
                        draft = null,
                        usedAi = false,
                        notice = "Nao foi possivel extrair os indicadores automaticamente. Preencha os dados manualmente."
                    )
                }
            }.getOrElse {
                ExtractionOutcome(
                    draft = null,
                    usedAi = false,
                    notice = "Modo offline ou falha na leitura automatica. Preencha os dados manualmente."
                )
            }
        }
    }

    private fun decodeAndCompressImage(context: Context, uri: Uri): ByteArray? {
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null

        val maxSide = 1280
        val largest = max(rawBitmap.width, rawBitmap.height)
        val scaled = if (largest > maxSide) {
            val ratio = maxSide.toFloat() / largest.toFloat()
            Bitmap.createScaledBitmap(
                rawBitmap,
                (rawBitmap.width * ratio).roundToInt().coerceAtLeast(1),
                (rawBitmap.height * ratio).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            rawBitmap
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (scaled !== rawBitmap) {
            scaled.recycle()
        }
        rawBitmap.recycle()
        return out.toByteArray()
    }

    private fun callGeminiVision(apiKey: String, base64Jpeg: String): ExtractedFitdaysDraft? {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()

        val prompt = (
            "Voce esta lendo um print de bioimpedancia do aplicativo Fitdays (balanca 8 eletrodos). " +
                "Extraia os indicadores globais e, se visiveis, um resumo curto dos dados segmentares " +
                "(tronco, bracos, pernas). Responda SOMENTE JSON compacto sem markdown e sem emojis: " +
                "{\"dateKey\":\"YYYY-MM-DD ou null\",\"weightKg\":number ou null," +
                "\"bodyFatPercent\":number ou null,\"muscleMassKg\":number ou null," +
                "\"visceralFat\":number ou null,\"bodyWaterPercent\":number ou null," +
                "\"segmentalNotes\":\"resumo curto de tronco/bracos/pernas ou string vazia\"}."
            ).replace("\"", "\\\"")

        val payload = """
            {
              "contents": [
                {
                  "parts": [
                    {"text": "$prompt"},
                    {"inlineData": {"mimeType": "image/jpeg", "data": "$base64Jpeg"}}
                  ]
                }
              ]
            }
        """.trimIndent()

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            val textMatch = Regex("\"text\"\\s*:\\s*\"(.*?)\"", RegexOption.DOT_MATCHES_ALL).find(body)
                ?: return null
            val rawInner = textMatch.groupValues[1]
                .replace("\\n", "\n")
                .replace("\\\"", "\"")
            val jsonObjMatch = Regex("\\{[^{}]*\\}").find(rawInner) ?: return null
            val parsed = moshi.adapter(GeminiBioJson::class.java).fromJson(jsonObjMatch.value) ?: return null

            val cleanDate = parsed.dateKey?.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) }
            val cleanWeight = parsed.weightKg?.takeIf { it in 25.0..250.0 }
            val cleanFat = parsed.bodyFatPercent?.takeIf { it in 3.0..70.0 }
            val cleanMuscle = parsed.muscleMassKg?.takeIf { it in 15.0..120.0 }
            val cleanVisceral = parsed.visceralFat?.takeIf { it in 1.0..40.0 }
            val cleanWater = parsed.bodyWaterPercent?.takeIf { it in 25.0..80.0 }

            return ExtractedFitdaysDraft(
                dateKey = cleanDate,
                weightKg = cleanWeight,
                bodyFatPercent = cleanFat,
                muscleMassKg = cleanMuscle,
                visceralFat = cleanVisceral,
                bodyWaterPercent = cleanWater,
                segmentalNotes = parsed.segmentalNotes?.trim().orEmpty()
            )
        }
    }
}
