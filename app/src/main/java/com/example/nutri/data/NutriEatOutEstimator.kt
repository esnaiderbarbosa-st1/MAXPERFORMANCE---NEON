package com.example.nutri.data

import com.example.BuildConfig
import com.example.nutri.models.DailyBalanceSummary
import com.example.nutri.models.EstimatedPlateItem
import com.example.nutri.models.MacroTotals
import com.example.nutri.models.NutriProfileId
import com.example.nutri.models.RebalanceRecommendation
import com.example.nutri.models.ResolvedMeal
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Motor offline + refinamento opcional via Gemini (gemini-2.5-flash) para o modal
 * "Comi Fora / Self-Service", com ancoragem proporcional no peso total da balanca (g)
 * e geracao automatica de recomendacao de rebalanceamento para as proximas refeicoes.
 */
object NutriEatOutEstimator {

    data class SelfServiceFoodProfile(
        val id: String,
        val displayName: String,
        val keywords: List<String>,
        val kcalPer100g: Double,
        val proteinPer100g: Double,
        val carbsPer100g: Double,
        val fatPer100g: Double,
        val defaultPortionGrams: Int,
        val spoonGrams: Int = 35,
        val ladleGrams: Int = 90,
        val sliceGrams: Int = 60,
        val unitGrams: Int = 55
    )

    data class EstimationResult(
        val items: List<EstimatedPlateItem>,
        val totals: MacroTotals,
        val totalEstimatedGrams: Int,
        val anchoredToScaleWeight: Boolean,
        val usedAiRefinement: Boolean
    )

    private val selfServiceTable: List<SelfServiceFoodProfile> = listOf(
        // CARNES / PROTEINAS SELF-SERVICE
        SelfServiceFoodProfile(
            id = "ss_maminha",
            displayName = "Maminha assada/grelhada",
            keywords = listOf("maminha", "fraldinha", "contrafile", "contra file", "contra-file"),
            kcalPer100g = 215.0,
            proteinPer100g = 26.5,
            carbsPer100g = 0.0,
            fatPer100g = 11.8,
            defaultPortionGrams = 120,
            sliceGrams = 60
        ),
        SelfServiceFoodProfile(
            id = "ss_picanha",
            displayName = "Picanha / Cupim",
            keywords = listOf("picanha", "cupim", "costela"),
            kcalPer100g = 265.0,
            proteinPer100g = 24.0,
            carbsPer100g = 0.0,
            fatPer100g = 18.5,
            defaultPortionGrams = 120,
            sliceGrams = 65
        ),
        SelfServiceFoodProfile(
            id = "ss_patinho_carne",
            displayName = "Carne magra / Alcatra / Patinho",
            keywords = listOf("patinho", "alcatra", "file mignon", "bife", "carne", "musculo", "lagarto", "acem"),
            kcalPer100g = 180.0,
            proteinPer100g = 29.0,
            carbsPer100g = 0.0,
            fatPer100g = 6.8,
            defaultPortionGrams = 120,
            sliceGrams = 60
        ),
        SelfServiceFoodProfile(
            id = "ss_frango",
            displayName = "Frango grelhado/assado",
            keywords = listOf("frango", "sobrecoxa", "peito de frango", "strogonoff de frango"),
            kcalPer100g = 165.0,
            proteinPer100g = 30.5,
            carbsPer100g = 0.0,
            fatPer100g = 4.0,
            defaultPortionGrams = 130,
            sliceGrams = 65
        ),
        SelfServiceFoodProfile(
            id = "ss_peixe",
            displayName = "Peixe grelhado (Tilapia/Merluza)",
            keywords = listOf("peixe", "tilapia", "merluza", "salmao", "atum"),
            kcalPer100g = 140.0,
            proteinPer100g = 25.5,
            carbsPer100g = 0.0,
            fatPer100g = 3.8,
            defaultPortionGrams = 130,
            sliceGrams = 65
        ),
        SelfServiceFoodProfile(
            id = "ss_porco",
            displayName = "Lombo / Bisteca suina",
            keywords = listOf("porco", "suino", "suina", "lombo", "bisteca", "pernil", "linguica"),
            kcalPer100g = 225.0,
            proteinPer100g = 25.0,
            carbsPer100g = 0.0,
            fatPer100g = 13.5,
            defaultPortionGrams = 120,
            sliceGrams = 60
        ),
        SelfServiceFoodProfile(
            id = "ss_ovo",
            displayName = "Ovo cozido/frito",
            keywords = listOf("ovo", "ovos", "omelete"),
            kcalPer100g = 155.0,
            proteinPer100g = 12.6,
            carbsPer100g = 1.0,
            fatPer100g = 10.8,
            defaultPortionGrams = 50,
            unitGrams = 50
        ),

        // CARBOIDRATOS / ACOMPANHAMENTOS
        SelfServiceFoodProfile(
            id = "ss_arroz",
            displayName = "Arroz branco cozido",
            keywords = listOf("arroz", "risoto"),
            kcalPer100g = 128.0,
            proteinPer100g = 2.5,
            carbsPer100g = 28.0,
            fatPer100g = 0.5,
            defaultPortionGrams = 100,
            spoonGrams = 40,
            ladleGrams = 110
        ),
        SelfServiceFoodProfile(
            id = "ss_feijao",
            displayName = "Feijao carioca/preto cozido",
            keywords = listOf("feijao", "feijoada", "tropeiro"),
            kcalPer100g = 76.0,
            proteinPer100g = 4.8,
            carbsPer100g = 14.0,
            fatPer100g = 0.6,
            defaultPortionGrams = 80,
            spoonGrams = 30,
            ladleGrams = 85
        ),
        SelfServiceFoodProfile(
            id = "ss_macarrao",
            displayName = "Macarrao / Massa",
            keywords = listOf("macarrao", "espaguete", "massa", "lasanha", "nhoque"),
            kcalPer100g = 158.0,
            proteinPer100g = 5.5,
            carbsPer100g = 29.0,
            fatPer100g = 2.2,
            defaultPortionGrams = 110,
            spoonGrams = 45
        ),
        SelfServiceFoodProfile(
            id = "ss_farofa",
            displayName = "Farofa pronta/manteiga",
            keywords = listOf("farofa", "farinha"),
            kcalPer100g = 405.0,
            proteinPer100g = 2.5,
            carbsPer100g = 75.0,
            fatPer100g = 10.5,
            defaultPortionGrams = 30,
            spoonGrams = 18
        ),
        SelfServiceFoodProfile(
            id = "ss_batata_frita",
            displayName = "Batata frita",
            keywords = listOf("batata frita", "fritas", "polenta frita"),
            kcalPer100g = 275.0,
            proteinPer100g = 3.5,
            carbsPer100g = 35.0,
            fatPer100g = 13.5,
            defaultPortionGrams = 80,
            spoonGrams = 35
        ),
        SelfServiceFoodProfile(
            id = "ss_batata_pure",
            displayName = "Batata cozida / Pure",
            keywords = listOf("batata", "pure", "escondidinho"),
            kcalPer100g = 96.0,
            proteinPer100g = 2.0,
            carbsPer100g = 19.5,
            fatPer100g = 1.4,
            defaultPortionGrams = 100,
            spoonGrams = 40
        ),
        SelfServiceFoodProfile(
            id = "ss_mandioca",
            displayName = "Mandioca / Aipim",
            keywords = listOf("mandioca", "aipim", "macaxeira"),
            kcalPer100g = 128.0,
            proteinPer100g = 0.8,
            carbsPer100g = 30.0,
            fatPer100g = 0.6,
            defaultPortionGrams = 90,
            sliceGrams = 45
        ),
        SelfServiceFoodProfile(
            id = "ss_cuscuz",
            displayName = "Cuscuz de milho",
            keywords = listOf("cuscuz"),
            kcalPer100g = 113.0,
            proteinPer100g = 2.3,
            carbsPer100g = 25.0,
            fatPer100g = 0.6,
            defaultPortionGrams = 100,
            spoonGrams = 35
        ),
        SelfServiceFoodProfile(
            id = "ss_pao",
            displayName = "Pao / Pao de queijo",
            keywords = listOf("pao", "torrada", "sanduiche", "wrap"),
            kcalPer100g = 265.0,
            proteinPer100g = 8.0,
            carbsPer100g = 49.0,
            fatPer100g = 3.8,
            defaultPortionGrams = 55,
            sliceGrams = 30,
            unitGrams = 50
        ),
        SelfServiceFoodProfile(
            id = "ss_queijo",
            displayName = "Queijo / Mucarela",
            keywords = listOf("queijo", "mucarela", "parmesao", "requeijao"),
            kcalPer100g = 300.0,
            proteinPer100g = 22.0,
            carbsPer100g = 3.0,
            fatPer100g = 22.5,
            defaultPortionGrams = 30,
            sliceGrams = 20,
            spoonGrams = 20
        ),

        // SALADAS / LEGUMES / MOLHOS
        SelfServiceFoodProfile(
            id = "ss_salada",
            displayName = "Salada verde / Legumes",
            keywords = listOf("salada", "alface", "rucula", "tomate", "pepino", "brocolis", "legumes", "cenoura", "couve", "vinagrete"),
            kcalPer100g = 28.0,
            proteinPer100g = 1.4,
            carbsPer100g = 4.6,
            fatPer100g = 0.4,
            defaultPortionGrams = 60,
            spoonGrams = 25
        ),
        SelfServiceFoodProfile(
            id = "ss_azeite",
            displayName = "Azeite / Molho salada",
            keywords = listOf("azeite", "maionese", "molho"),
            kcalPer100g = 650.0,
            proteinPer100g = 0.5,
            carbsPer100g = 3.0,
            fatPer100g = 72.0,
            defaultPortionGrams = 8,
            spoonGrams = 8
        )
    )

    private val defaultBalancedPlate = SelfServiceFoodProfile(
        id = "ss_generic",
        displayName = "Prato Self-Service misto",
        keywords = emptyList(),
        kcalPer100g = 148.0,
        proteinPer100g = 11.5,
        carbsPer100g = 14.5,
        fatPer100g = 4.8,
        defaultPortionGrams = 300
    )

    /**
     * Estima os macros 100% offline a partir do texto livre e, quando informado,
     * ancora proporcionalmente todos os itens para fechar EXATAMENTE no peso da balanca (g).
     */
    fun estimateOffline(
        description: String,
        scaleWeightGrams: Int?
    ): EstimationResult {
        val clauses = description
            .split(Regex("[,;\\n]+|\\s+e\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        data class RawParsed(
            val profile: SelfServiceFoodProfile,
            val clause: String,
            val rawGrams: Double
        )

        val parsed = mutableListOf<RawParsed>()
        for (clause in clauses) {
            val norm = NutriIngredientCatalog.normalize(clause)
            val matched = findBestFoodProfile(norm) ?: continue
            val grams = estimateClauseGrams(norm, matched)
            parsed.add(RawParsed(matched, clause, grams))
        }

        if (parsed.isEmpty()) {
            val fallbackWeight = (scaleWeightGrams ?: 300).coerceAtLeast(30)
            val item = buildEstimatedItem(
                profile = defaultBalancedPlate,
                rawClause = description.trim().ifEmpty { "Prato self-service" },
                grams = fallbackWeight
            )
            val totals = MacroTotals(item.calories, item.proteinG, item.carbsG, item.fatG)
            return EstimationResult(
                items = listOf(item),
                totals = totals,
                totalEstimatedGrams = fallbackWeight,
                anchoredToScaleWeight = scaleWeightGrams != null && scaleWeightGrams > 0,
                usedAiRefinement = false
            )
        }

        val rawSum = parsed.sumOf { it.rawGrams }.coerceAtLeast(1.0)
        val anchorWeight = scaleWeightGrams?.takeIf { it > 0 }
        val scaleFactor = if (anchorWeight != null) anchorWeight.toDouble() / rawSum else 1.0

        val scaledGrams = parsed.map { max(1, (it.rawGrams * scaleFactor).roundToInt()) }.toMutableList()
        if (anchorWeight != null && scaledGrams.isNotEmpty()) {
            val diff = anchorWeight - scaledGrams.sum()
            if (diff != 0) {
                val maxIdx = scaledGrams.indices.maxByOrNull { scaledGrams[it] } ?: 0
                scaledGrams[maxIdx] = max(1, scaledGrams[maxIdx] + diff)
            }
        }

        val estimatedItems = parsed.mapIndexed { idx, entry ->
            buildEstimatedItem(
                profile = entry.profile,
                rawClause = entry.clause,
                grams = scaledGrams[idx]
            )
        }

        val totals = estimatedItems.fold(MacroTotals()) { acc, it ->
            acc + MacroTotals(it.calories, it.proteinG, it.carbsG, it.fatG)
        }.let {
            it.copy(
                proteinG = roundOneDecimal(it.proteinG),
                carbsG = roundOneDecimal(it.carbsG),
                fatG = roundOneDecimal(it.fatG)
            )
        }

        return EstimationResult(
            items = estimatedItems,
            totals = totals,
            totalEstimatedGrams = estimatedItems.sumOf { it.estimatedGrams },
            anchoredToScaleWeight = anchorWeight != null,
            usedAiRefinement = false
        )
    }

    /**
     * Tenta refinar a estimativa via gemini-2.5-flash se houver chave valida configurada em BuildConfig.
     * Em qualquer erro de rede, ausencia de chave ou resposta invalida, retorna silenciosamente a estimativa offline.
     */
    suspend fun estimateWithOptionalAiRefinement(
        description: String,
        scaleWeightGrams: Int?
    ): EstimationResult {
        val offline = estimateOffline(description, scaleWeightGrams)
        val apiKey = runCatching { BuildConfig.GEMINI_API_KEY_1 }.getOrDefault("")
        if (apiKey.isBlank() || apiKey.contains("MY_GEMINI") || apiKey.contains("placeholder")) {
            return offline
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                callGeminiShortRefinement(apiKey, description, scaleWeightGrams, offline)
            }.getOrDefault(offline)
        }
    }

    /**
     * Gera recomendacao discreta de rebalanceamento comparando o prato self-service
     * com a refeicao substituida (ou meta restante se lancamento avulso).
     */
    fun buildRebalanceRecommendation(
        profileId: NutriProfileId,
        eatOutTotals: MacroTotals,
        replacedMeal: ResolvedMeal?,
        balanceAfter: DailyBalanceSummary
    ): RebalanceRecommendation {
        val refTotals = replacedMeal?.totals ?: MacroTotals(
            calories = (balanceAfter.targets.calories * 0.30).roundToInt(),
            proteinG = roundOneDecimal(balanceAfter.targets.proteinG * 0.30),
            carbsG = roundOneDecimal(balanceAfter.targets.carbsG * 0.30),
            fatG = roundOneDecimal(balanceAfter.targets.fatG * 0.25)
        )

        val deltaKcal = eatOutTotals.calories - refTotals.calories
        val deltaP = roundOneDecimal(eatOutTotals.proteinG - refTotals.proteinG)
        val deltaC = roundOneDecimal(eatOutTotals.carbsG - refTotals.carbsG)
        val deltaG = roundOneDecimal(eatOutTotals.fatG - refTotals.fatG)

        val fatWarning = deltaG >= 4.0 || balanceAfter.isFatAmberAlertActive

        val title = when {
            fatWarning -> "Rebalancear Gordura nas Proximas Refeicoes"
            deltaKcal >= 150 -> "Ajuste Calorico Recomendado"
            deltaP <= -12.0 -> "Reforco Proteico Sugerido"
            else -> "Prato Alinhado com a Meta"
        }

        val deltaFatText = if (deltaG >= 0) "+${NutriCalculator.formatDec(deltaG)}g" else "${NutriCalculator.formatDec(deltaG)}g"
        val deltaKcalText = if (deltaKcal >= 0) "+$deltaKcal kcal" else "$deltaKcal kcal"

        val summary = if (replacedMeal != null) {
            "Comparado a ${replacedMeal.slot.title}: $deltaKcalText | Gordura $deltaFatText | Proteina ${signedDec(deltaP)}g."
        } else {
            "Lancamento avulso somado ao dia: ${eatOutTotals.calories} kcal (P:${NutriCalculator.formatDec(eatOutTotals.proteinG)}g C:${NutriCalculator.formatDec(eatOutTotals.carbsG)}g G:${NutriCalculator.formatDec(eatOutTotals.fatG)}g)."
        }

        val actionHint = when {
            fatWarning && profileId == NutriProfileId.ESNAIDER ->
                "Puxou gordura acima do previsto ($deltaFatText). Sugestao: reduza mucarela ou pasta de amendoim no lanche e priorize peito de frango ou tilapia no jantar."
            fatWarning && profileId == NutriProfileId.ALYNE ->
                "Puxou gordura acima do previsto ($deltaFatText). Sugestao: reduza pasta de amendoim/mucarela na proxima refeicao e priorize frango ou atum ao natural no jantar."
            deltaC >= 18.0 ->
                "Carboidrato acima do previsto (${signedDec(deltaC)}g). Sugestao: reduza 30% a 40% do arroz, pao ou cuscuz na proxima refeicao."
            deltaP <= -12.0 ->
                "Proteina abaixo da refeicao original (${signedDec(deltaP)}g). Sugestao: acrescente +30g de frango ou +15g de whey na proxima refeicao."
            deltaKcal >= 150 ->
                "Saldo calorico $deltaKcalText acima da ficha original. Sugestao: enxugue porcoes de carboidrato e gordura no jantar."
            else ->
                "Excelente escolha fora de casa. Siga normalmente o restante do plano diario."
        }

        return RebalanceRecommendation(
            title = title,
            summary = summary,
            actionHint = actionHint,
            isFatWarning = fatWarning,
            deltaCalories = deltaKcal,
            deltaProteinG = deltaP,
            deltaCarbsG = deltaC,
            deltaFatG = deltaG
        )
    }

    private fun findBestFoodProfile(normalizedClause: String): SelfServiceFoodProfile? {
        for (profile in selfServiceTable) {
            if (profile.keywords.any { kw -> normalizedClause.contains(kw) }) {
                return profile
            }
        }
        return null
    }

    private fun estimateClauseGrams(norm: String, profile: SelfServiceFoodProfile): Double {
        // 1. Gramatura explicita no texto (ex: "120g", "150 gramas")
        val explicitGrams = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:g|gr|gramas?)\\b").find(norm)
        if (explicitGrams != null) {
            val value = explicitGrams.groupValues[1].replace(",", ".").toDoubleOrNull()
            if (value != null && value > 0) return value
        }

        val qty = extractQuantity(norm)
        val isRasa = norm.contains("rasa") || norm.contains("pequena") || norm.contains("fina")
        val isCheia = norm.contains("cheia") || norm.contains("grande") || norm.contains("generosa")
        val modifier = when {
            isRasa -> 0.78
            isCheia -> 1.25
            else -> 1.0
        }

        val unitBase = when {
            norm.contains("concha") -> profile.ladleGrams.toDouble()
            norm.contains("escumadeira") -> (profile.spoonGrams * 2.2)
            norm.contains("colher") -> profile.spoonGrams.toDouble()
            norm.contains("fatia") || norm.contains("file") || norm.contains("bife") || norm.contains("pedaco") -> profile.sliceGrams.toDouble()
            norm.contains("unidade") || norm.contains(" un") -> profile.unitGrams.toDouble()
            qty != null && profile.id == "ss_ovo" -> profile.unitGrams.toDouble()
            else -> profile.defaultPortionGrams.toDouble()
        }

        val count = qty ?: 1.0
        return max(10.0, count * unitBase * modifier)
    }

    private fun extractQuantity(norm: String): Double? {
        val numMatch = Regex("\\b(\\d+(?:[.,]\\d+)?)\\b").find(norm)
        if (numMatch != null) {
            return numMatch.groupValues[1].replace(",", ".").toDoubleOrNull()
        }
        return when {
            norm.contains("meia ") || norm.contains("meio ") -> 0.5
            norm.contains("quatro ") -> 4.0
            norm.contains("tres ") -> 3.0
            norm.contains("dois ") || norm.contains("duas ") -> 2.0
            norm.contains("um ") || norm.contains("uma ") -> 1.0
            else -> null
        }
    }

    private fun buildEstimatedItem(
        profile: SelfServiceFoodProfile,
        rawClause: String,
        grams: Int
    ): EstimatedPlateItem {
        val factor = grams / 100.0
        return EstimatedPlateItem(
            name = profile.displayName,
            rawClause = rawClause,
            estimatedGrams = grams,
            calories = (profile.kcalPer100g * factor).roundToInt(),
            proteinG = roundOneDecimal(profile.proteinPer100g * factor),
            carbsG = roundOneDecimal(profile.carbsPer100g * factor),
            fatG = roundOneDecimal(profile.fatPer100g * factor)
        )
    }

    private data class AiRefineJson(
        val calories: Int? = null,
        val proteinG: Double? = null,
        val carbsG: Double? = null,
        val fatG: Double? = null
    )

    private fun callGeminiShortRefinement(
        apiKey: String,
        description: String,
        scaleWeightGrams: Int?,
        offline: EstimationResult
    ): EstimationResult {
        val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val weightHint = if (scaleWeightGrams != null && scaleWeightGrams > 0) {
            "Peso total exato na balanca: ${scaleWeightGrams}g."
        } else {
            "Peso total estimado: ${offline.totalEstimatedGrams}g."
        }
        val prompt = (
            "Estime macros de um prato self-service brasileiro. " +
                "Descricao: \"$description\". $weightHint " +
                "Responda SOMENTE JSON compacto sem markdown: " +
                "{\"calories\":int,\"proteinG\":number,\"carbsG\":number,\"fatG\":number}."
            ).replace("\"", "\\\"")

        val payload = """{"contents":[{"parts":[{"text":"$prompt"}]}]}"""
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return offline
            val body = resp.body?.string().orEmpty()
            val textMatch = Regex("\"text\"\\s*:\\s*\"(.*?)\"", RegexOption.DOT_MATCHES_ALL).find(body)
                ?: return offline
            val rawInner = textMatch.groupValues[1]
                .replace("\\n", "\n")
                .replace("\\\"", "\"")
            val jsonObjMatch = Regex("\\{[^{}]*\"calories\"[^{}]*\\}").find(rawInner) ?: return offline
            val parsed = moshi.adapter(AiRefineJson::class.java).fromJson(jsonObjMatch.value) ?: return offline
            val cal = parsed.calories?.takeIf { it in 50..2500 } ?: return offline
            val p = parsed.proteinG?.takeIf { it in 0.0..200.0 } ?: return offline
            val c = parsed.carbsG?.takeIf { it in 0.0..300.0 } ?: return offline
            val g = parsed.fatG?.takeIf { it in 0.0..150.0 } ?: return offline

            return offline.copy(
                totals = MacroTotals(
                    calories = cal,
                    proteinG = roundOneDecimal(p),
                    carbsG = roundOneDecimal(c),
                    fatG = roundOneDecimal(g)
                ),
                usedAiRefinement = true
            )
        }
    }

    private fun signedDec(value: Double): String =
        if (value >= 0.0) "+${NutriCalculator.formatDec(value)}" else NutriCalculator.formatDec(value)

    private fun roundOneDecimal(value: Double): Double = (value * 10.0).roundToInt() / 10.0
}
