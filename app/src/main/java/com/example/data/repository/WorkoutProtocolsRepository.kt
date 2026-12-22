package com.example.data.repository

import com.example.data.model.ProtocolExercise
import com.example.data.model.Workout
import com.example.data.model.WorkoutExercise
import com.example.data.model.WorkoutProtocol
import com.example.data.model.WorkoutSet

object WorkoutProtocolsRepository {

    val ALL_PROTOCOLS: List<WorkoutProtocol> = listOf(
        WorkoutProtocol(
            id = "protocol_fb_a",
            name = "Full Body A",
            category = "FULL_BODY",
            frequency = "3x por semana (Ciclo A → B → C)",
            description = "Força Geral Anti-Fadiga SNC (Zig-Zag Inferior ⇄ Superior) — Máx 1 axial na sessão e prioridade para Torre de Placas/Polias.",
            exercises = listOf(
                ProtocolExercise("Agachamento Livre com Barra", "ou Agachamento no Smith", 4, "6-10", "1. Perna (Único Axial da Sessão): Mantenha o tronco firme e desça controlando o peso sem valgo dinâmico.", "Quadríceps", restTimeSeconds = 120),
                ProtocolExercise("Supino Reto com Barra", "ou Supino Máquina", 3, "8-10", "2. Superior Empurrar: Escápulas aduzidas no banco, descida controlada até a linha do esterno.", "Peito", restTimeSeconds = 90),
                ProtocolExercise("Cadeira Flexora", "ou Mesa Flexora", 3, "10-12", "3. Perna Guiado (Zero Carga Axial): Foque na contração de pico dos isquiotibiais mantendo o quadril apoiado.", "Posterior de Coxa", restTimeSeconds = 75),
                ProtocolExercise("Remada Sentada na Máquina (Torre de Placas)", "ou Remada Baixa Triângulo", 3, "8-12", "4. Superior Puxar (Torre de Placas • Zero Fadiga Lombar): Puxe focando em espremer as escápulas com tronco estável.", "Costas", restTimeSeconds = 90),
                ProtocolExercise("Cadeira Extensora", "ou Leg Press Horizontal", 3, "10-12", "5. Perna Guiado: Estímulo tensional limpo para quadríceps sem comprimir a coluna.", "Quadríceps", restTimeSeconds = 75),
                ProtocolExercise("Desenvolvimento na Máquina", "ou Desenvolvimento Halteres", 3, "8-12", "6. Ombros Guiado: Empurre com estabilidade escapular sem hiperextender a lombar.", "Ombros", restTimeSeconds = 75),
                ProtocolExercise("Encolhimento Halteres", "ou Encolhimento com Barra", 3, "10-12", "7. Trapézio / Cintura Escapular: Eleve as escápulas verticalmente segurando 2s no pico de contração.", "Trapézio", restTimeSeconds = 60),
                ProtocolExercise("Panturrilha em Pé na Máquina", "ou Panturrilha no Leg Press", 4, "12-15", "8. Panturrilha: Amplitude máxima no alongamento do tendão de Aquiles e pausa de 1s no topo.", "Panturrilha", restTimeSeconds = 60),
                ProtocolExercise("Tríceps Corda Polia", "ou Tríceps Pulley Barra", 3, "10-12", "9. Braços / Finalizador na Polia: Extensão completa com tensão contínua do cabo.", "Tríceps", restTimeSeconds = 60)
            )
        ),
        WorkoutProtocol(
            id = "protocol_fb_b",
            name = "Full Body B",
            category = "FULL_BODY",
            frequency = "3x por semana (Ciclo A → B → C)",
            description = "Ênfase Tronco / Upper + Pernas Guiado (Zig-Zag Inferior ⇄ Superior) — Zero carga axial na coluna, ideal pós-corrida.",
            exercises = listOf(
                ProtocolExercise("Cadeira Extensora", "ou Leg Press Horizontal", 3, "10-12", "1. Perna Guiado: Estímulo controlado de quadríceps em torre de placas sem impacto articular.", "Quadríceps", restTimeSeconds = 75),
                ProtocolExercise("Supino Declinado Máquina Total Health", "ou Supino Máquina", 3, "8-12", "2. Superior Empurrar: Máquina articulada convergente com controle excêntrico.", "Peito", restTimeSeconds = 90),
                ProtocolExercise("Cadeira Flexora", "ou Mesa Flexora", 3, "10-12", "3. Perna Posterior Guiado: Controle excêntrico suave para proteção e irrigação dos isquiotibiais.", "Posterior de Coxa", restTimeSeconds = 75),
                ProtocolExercise("Puxada Alta na Polia", "ou Puxada Alta Máquina Anilhas", 4, "8-12", "4. Superior Puxar (Torre de Placas): Puxe a barra em direção ao peito conduzindo a força pelos cotovelos.", "Costas", restTimeSeconds = 90),
                ProtocolExercise("Remada Sentada na Máquina (Torre de Placas)", "ou Remada Sentada Articulada (Disco — Ultrawod)", 3, "8-12", "5. Dorsal Densidade Guiada: Tracionamento dorsal horizontal sem sobrecarregar a lombar.", "Costas", restTimeSeconds = 90),
                ProtocolExercise("Elevação Lateral Halteres", "ou Elevação Lateral na Polia", 3, "12-15", "6. Ombros: Eleve até a altura dos ombros mantendo controle na descida.", "Ombros", restTimeSeconds = 60),
                ProtocolExercise("Face Pull", "ou Remada Alta Polia", 3, "12-15", "7. Trapézio / Cintura Escapular: Puxe a corda na direção da testa com rotação externa e retração escapular.", "Trapézio", restTimeSeconds = 60),
                ProtocolExercise("Panturrilha no Leg Press", "ou Panturrilha Sentado", 4, "12-15", "8. Panturrilha: Empurre com a ponta dos pés controlando a fase excêntrica sem quicar.", "Panturrilha", restTimeSeconds = 60),
                ProtocolExercise("Rosca Martelo", "ou Rosca Alternada Halteres", 3, "10-12", "9. Braços: Trabalho com halteres focando no braquial e bíceps.", "Bíceps", restTimeSeconds = 60)
            )
        ),
        WorkoutProtocol(
            id = "protocol_fb_c",
            name = "Full Body C",
            category = "FULL_BODY",
            frequency = "3x por semana (Ciclo A → B → C)",
            description = "Ênfase Posterior / Glúteos Anti-Fadiga SNC (Zig-Zag Inferior ⇄ Superior) — RDL como único axial e costura alternada com superiores.",
            exercises = listOf(
                ProtocolExercise("Terra Romeno com Barra (RDL)", "ou Stiff com Barra, Terra Romeno na Máquina Articulada", 4, "8-10", "1. Perna (Único Axial da Sessão): Coluna perfeitamente neutra e peito aberto, descendo a barra rente às canelas.", "Posterior de Coxa", restTimeSeconds = 120),
                ProtocolExercise("Supino Inclinado Halteres", "ou Supino Inclinado com Barra", 3, "8-12", "2. Superior Empurrar (Descanso Lombar): Composto multiarticular com banco a 30°-45°.", "Peito", restTimeSeconds = 90),
                ProtocolExercise("Standing Hip Thrust", "ou Elevação Pélvica Articulada (Disco — Total Health)", 3, "8-12", "3. Perna / Glúteo: Extensão potente de quadril focando em glúteos com zero compressão axial.", "Glúteos", restTimeSeconds = 90),
                ProtocolExercise("Remada Sentada na Máquina (Torre de Placas)", "ou Remada Baixa Triângulo", 3, "8-12", "4. Superior Puxar (Torre de Placas • Zero Carga Axial Lombar): Tracionamento dorsal guiado poupando o SNC e eretores da espinha.", "Costas", restTimeSeconds = 90),
                ProtocolExercise("Leg Press Horizontal", "ou Cadeira Extensora", 3, "10-12", "5. Perna Guiado: Empuxo guiado na máquina com coluna totalmente apoiada.", "Quadríceps", restTimeSeconds = 90),
                ProtocolExercise("Desenvolvimento na Máquina", "ou Desenvolvimento Halteres", 3, "10-12", "6. Ombros Guiado: Empurre acima da cabeça mantendo o abdômen contraído e costas apoiadas.", "Ombros", restTimeSeconds = 75),
                ProtocolExercise("Remada Alta Polia", "ou Face Pull", 3, "10-12", "7. Trapézio / Cintura Escapular: Tracionamento vertical controlado focando em trapézio superior e deltoide posterior.", "Trapézio", restTimeSeconds = 60),
                ProtocolExercise("Panturrilha Sentado", "ou Panturrilha em Pé na Máquina", 4, "12-15", "8. Panturrilha: Estímulo direto no sóleo e gastrocnêmio com pausa no alongamento máximo.", "Panturrilha", restTimeSeconds = 60),
                ProtocolExercise("Abdominal Infra Solo", "ou Elevação de Pernas no Solo", 3, "12-15", "9. Core (Peso Corporal): Eleve o quadril do solo controladamente para ativação completa do abdômen inferior.", "Abdominais", restTimeSeconds = 45)
            )
        ),
        WorkoutProtocol(
            id = "protocol_ppl_sup_inf",
            name = "PPL Superior/Inferior",
            category = "PPL",
            frequency = "5x por semana (SEG a SEX)",
            description = "Divisão de alta frequência separada por padrões de empurrar, puxar e membros inferiores.",
            exercises = listOf(
                ProtocolExercise("Supino Inclinado com Barra", "ou Supino Inclinado Halteres", 4, "8-10", "Sessões de Superior (SEG/QUI): Foco no peitoral superior e deltoide anterior.", "Peito", restTimeSeconds = 90),
                ProtocolExercise("Puxada Alta Máquina Anilhas", "ou Puxada Alta na Polia", 4, "8-12", "Sessões de Inferior/Costas (TER/SEX): Foco na largura e densidade de dorsais.", "Costas", restTimeSeconds = 90),
                ProtocolExercise("Agachamento Livre Barra", "ou Agachamento no Smith", 4, "8-10", "Sessão de Pernas (QUA): Base pesada para quadríceps e glúteos.", "Quadríceps", restTimeSeconds = 120),
                ProtocolExercise("Elevação Lateral Halteres", "ou Elevação Lateral na Polia", 4, "12-15", "Desenvolvimento dos deltoides laterais para proporção física.", "Ombros", restTimeSeconds = 60),
                ProtocolExercise("Encolhimento Halteres", "ou Encolhimento com Barra", 3, "12-15", "Hipertrofia e força de trapézio superior com contração de pico.", "Trapézio", restTimeSeconds = 60),
                ProtocolExercise("Mesa Flexora", "ou Cadeira Flexora", 4, "10-12", "Fortalecimento isolado de isquiotibiais na flexão de joelho.", "Posterior de Coxa", restTimeSeconds = 90),
                ProtocolExercise("Panturrilha em Pé na Máquina", "ou Panturrilha Sentado", 4, "12-15", "Trabalho direto de gastrocnêmio e sóleo.", "Panturrilha", restTimeSeconds = 60),
                ProtocolExercise("Tríceps Corda Polia", "ou Tríceps Pulley Barra", 3, "10-12", "Isolamento das 3 cabeças do tríceps na polia.", "Tríceps", restTimeSeconds = 60),
                ProtocolExercise("Rosca Direta Barra W", "ou Rosca Scott Barra W", 3, "10-12", "Desenvolvimento de bíceps e braquial com barra W.", "Bíceps", restTimeSeconds = 60),
                ProtocolExercise("Prancha Isométrica", "ou Prancha Lateral", 3, "30-45s", "Estabilização isométrica de core e controle lombar.", "Abdominais", restTimeSeconds = 45)
            )
        ),
        WorkoutProtocol(
            id = "protocol_mobility_recovery",
            name = "Mobilidade & Recuperação Ativa (15 min)",
            category = "MOBILIDADE",
            frequency = "Livre • Dias de Descanso e Regeneração",
            description = "Sessão regenerativa de 15 min de baixa carga interna para blindar o Sistema Nervoso Central (SNC), tendões, articulações e acelerar a recuperação muscular.",
            exercises = listOf(
                ProtocolExercise("Mobilidade de Quadril 90/90 e Cápsula Articular", "ou Alongamento Borboleta", 2, "10-12", "Movimento controlado de rotação interna e externa do quadril, mantendo o peito ereto.", "Mobilidade", restTimeSeconds = 45),
                ProtocolExercise("Rotação Torácica e Abertura Escapular no Solo", "ou Rotação Torácica em 4 Apoios", 2, "10-12", "Apoie os joelhos e alcance longe abrindo a cintura escapular com respiração profunda.", "Mobilidade", restTimeSeconds = 45),
                ProtocolExercise("Alongamento Dinâmico Posterior e Tornozelo", "ou Mobilidade de Tornozelo na Parede", 2, "12-15", "Mobilize a cadeia posterior e tornozelo suavemente sem forçar o limite doloroso.", "Mobilidade", restTimeSeconds = 45),
                ProtocolExercise("Descompressão Lombar (Cat-Cow e Child's Pose)", "ou Postura da Criança", 2, "10-12", "Alterne flexão e extensão suave da coluna e descanse quadril sobre calcanhares.", "Mobilidade", restTimeSeconds = 45)
            )
        )
    )

    fun isCalfExercise(ex: WorkoutExercise): Boolean {
        val n = ex.name.lowercase()
        val c = ex.category.lowercase()
        return n.contains("panturrilha") || n.contains("gêmeos") || n.contains("gemeos") ||
            n.contains("soleo") || n.contains("sóleo") || c.contains("panturrilha")
    }

    fun isTrapsOrScapularExercise(ex: WorkoutExercise): Boolean {
        val n = ex.name.lowercase()
        val c = ex.category.lowercase()
        return n.contains("encolhimento") || n.contains("trapézio") || n.contains("trapezio") ||
            n.contains("face pull") || n.contains("remada alta") || c.contains("trapézio") || c.contains("trapezio")
    }

    /**
     * Garante que qualquer treino Full Body (Full Body A, B, C ou Recalculated Split)
     * inclua obrigatoriamente trabalho direto de Trapézio / Cintura Escapular e Panturrilha.
     */
    fun ensureCalfAndTrapsInExercises(workoutName: String, exercises: List<WorkoutExercise>): List<WorkoutExercise> {
        val lowerName = workoutName.lowercase()
        val isFullBody = lowerName.contains("full body") || lowerName.contains("corpo inteiro")
        if (!isFullBody || exercises.isEmpty()) return exercises

        val result = exercises.toMutableList()
        val hasTraps = result.any { isTrapsOrScapularExercise(it) }
        val hasCalf = result.any { isCalfExercise(it) }
        if (hasTraps && hasCalf) return result

        val isVariantB = lowerName.contains("full body b")
        val isVariantC = lowerName.contains("full body c")

        if (!hasTraps) {
            val (trapId, trapName, trapEq, trapReps, trapWeight) = when {
                isVariantB -> Quintuple("trapezio_face_pull", "Face Pull na Polia com Corda", "Polia", 15, 15f)
                isVariantC -> Quintuple("trapezio_remada_alta", "Remada Alta na Polia", "Polia", 12, 20f)
                else -> Quintuple("trapezio_encolhimento_halter", "Encolhimento de Ombros com Halteres", "Halteres", 12, 16f)
            }
            val trapExercise = WorkoutExercise(
                id = "ex_trap_${java.util.UUID.randomUUID()}",
                exerciseId = trapId,
                name = trapName,
                category = "Trapézio",
                equipment = trapEq,
                restTimeSeconds = 60,
                progressionType = "Linear",
                movementPattern = "Trapézio",
                blockType = "Acessórios",
                sets = (1..3).map { sIdx ->
                    WorkoutSet(
                        id = "set_trap_${java.util.UUID.randomUUID()}_$sIdx",
                        index = sIdx,
                        reps = trapReps,
                        weight = trapWeight,
                        completed = false
                    )
                }
            )
            result.add(trapExercise)
        }

        if (!hasCalf) {
            val (calfId, calfName, calfEq, calfWeight) = when {
                isVariantB -> Quadruple("panturrilha_leg_press", "Panturrilha no Leg Press", "Máquina", 60f)
                isVariantC -> Quadruple("panturrilha_sentado", "Panturrilha Sentado na Máquina", "Máquina", 30f)
                else -> Quadruple("panturrilha_em_pe", "Panturrilha em Pé na Máquina", "Máquina", 40f)
            }
            val calfExercise = WorkoutExercise(
                id = "ex_calf_${java.util.UUID.randomUUID()}",
                exerciseId = calfId,
                name = calfName,
                category = "Panturrilha",
                equipment = calfEq,
                restTimeSeconds = 60,
                progressionType = "Linear",
                movementPattern = "Panturrilha",
                blockType = "Acessórios",
                sets = (1..4).map { sIdx ->
                    WorkoutSet(
                        id = "set_calf_${java.util.UUID.randomUUID()}_$sIdx",
                        index = sIdx,
                        reps = 15,
                        weight = calfWeight,
                        completed = false
                    )
                }
            )
            result.add(calfExercise)
        }

        return result
    }

    fun ensureCalfAndTrapsForFullBody(workout: Workout): Workout {
        val lowerName = workout.name.lowercase()
        val isFullBody = lowerName.contains("full body") || lowerName.contains("corpo inteiro") ||
            workout.id.contains("protocol_fb_") || workout.id.contains("full_body")
        if (!isFullBody) return workout

        val parsed = try {
            com.example.utils.JsonUtils.parseWorkoutExercises(workout.exercisesJson)
        } catch (_: Exception) {
            emptyList()
        }
        if (parsed.isEmpty()) return workout
        val enriched = ensureCalfAndTrapsInExercises(workout.name.ifBlank { workout.id }, parsed)
        if (enriched.size == parsed.size) return workout
        return workout.copy(
            exercisesJson = com.example.utils.JsonUtils.serializeWorkoutExercises(enriched)
        )
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
    private data class Quintuple<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

    internal data class ParsedProtocolPrescription(
        val executionType: String,
        val rawPrescription: String,
        val minReps: Int?,
        val maxReps: Int?,
        val targetRepsForSet: Int,
        val targetDurationSeconds: Int?
    )

    private val TIME_MINUTE_RANGE_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*(?:-|a|–)\s*(\d+(?:[.,]\d+)?)\s*(?:min|minutos?)\b""", RegexOption.IGNORE_CASE)
    private val TIME_MINUTE_SINGLE_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*(?:min|minutos?)\b""", RegexOption.IGNORE_CASE)
    private val TIME_SECOND_RANGE_REGEX = Regex("""(\d+)\s*(?:-|a|–)\s*(\d+)\s*(?:s|seg|segundos?)\b""", RegexOption.IGNORE_CASE)
    private val TIME_SECOND_SINGLE_REGEX = Regex("""(\d+)\s*(?:s|seg|segundos?)\b""", RegexOption.IGNORE_CASE)
    private val REPS_RANGE_REGEX = Regex("""(\d+)\s*(?:-|a|–)\s*(\d+)""")
    private val REPS_SINGLE_REGEX = Regex("""(\d+)""")

    internal fun parseProtocolPrescription(raw: String): ParsedProtocolPrescription {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParsedProtocolPrescription(
                executionType = "REPS",
                rawPrescription = "10",
                minReps = 10,
                maxReps = 10,
                targetRepsForSet = 10,
                targetDurationSeconds = null
            )
        }

        val primarySegment = trimmed.substringBefore("/").trim().ifEmpty { trimmed }

        TIME_MINUTE_RANGE_REGEX.find(primarySegment)?.let { match ->
            val maxMin = match.groupValues[2].replace(",", ".").toDoubleOrNull()
                ?: match.groupValues[1].replace(",", ".").toDoubleOrNull()
                ?: 1.0
            val durationSec = kotlin.math.round(maxMin * 60.0).toInt().coerceAtLeast(1)
            return ParsedProtocolPrescription(
                executionType = "TEMPO",
                rawPrescription = trimmed,
                minReps = null,
                maxReps = null,
                targetRepsForSet = 0,
                targetDurationSeconds = durationSec
            )
        }

        TIME_MINUTE_SINGLE_REGEX.find(primarySegment)?.let { match ->
            val mins = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: 1.0
            val durationSec = kotlin.math.round(mins * 60.0).toInt().coerceAtLeast(1)
            return ParsedProtocolPrescription(
                executionType = "TEMPO",
                rawPrescription = trimmed,
                minReps = null,
                maxReps = null,
                targetRepsForSet = 0,
                targetDurationSeconds = durationSec
            )
        }

        TIME_SECOND_RANGE_REGEX.find(primarySegment)?.let { match ->
            val minSec = match.groupValues[1].toIntOrNull() ?: 30
            val maxSec = match.groupValues[2].toIntOrNull()?.coerceAtLeast(minSec) ?: minSec
            return ParsedProtocolPrescription(
                executionType = "TEMPO",
                rawPrescription = trimmed,
                minReps = null,
                maxReps = null,
                targetRepsForSet = 0,
                targetDurationSeconds = maxSec.coerceAtLeast(1)
            )
        }

        TIME_SECOND_SINGLE_REGEX.find(primarySegment)?.let { match ->
            val secs = match.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 30
            return ParsedProtocolPrescription(
                executionType = "TEMPO",
                rawPrescription = trimmed,
                minReps = null,
                maxReps = null,
                targetRepsForSet = 0,
                targetDurationSeconds = secs
            )
        }

        REPS_RANGE_REGEX.find(primarySegment)?.let { match ->
            val minVal = match.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 8
            val maxVal = match.groupValues[2].toIntOrNull()?.coerceAtLeast(minVal) ?: minVal
            return ParsedProtocolPrescription(
                executionType = "REPS",
                rawPrescription = trimmed,
                minReps = minVal,
                maxReps = maxVal,
                targetRepsForSet = maxVal,
                targetDurationSeconds = null
            )
        }

        REPS_SINGLE_REGEX.find(primarySegment)?.let { match ->
            val single = match.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 10
            return ParsedProtocolPrescription(
                executionType = "REPS",
                rawPrescription = trimmed,
                minReps = single,
                maxReps = single,
                targetRepsForSet = single,
                targetDurationSeconds = null
            )
        }

        return ParsedProtocolPrescription(
            executionType = "REPS",
            rawPrescription = trimmed,
            minReps = 10,
            maxReps = 10,
            targetRepsForSet = 10,
            targetDurationSeconds = null
        )
    }

    private fun resolveProtocolRestSeconds(
        ex: ProtocolExercise,
        parsed: ParsedProtocolPrescription
    ): Int {
        ex.restTimeSeconds?.takeIf { it > 0 }?.let { return it }

        val lowerName = ex.name.lowercase()
        val lowerGroup = ex.muscleGroup.lowercase()
        return when {
            parsed.executionType == "TEMPO" || lowerGroup.contains("mobilidade") || lowerGroup.contains("abdom") -> 45
            lowerName.contains("agachamento") || lowerName.contains("terra") || lowerName.contains("rdl") || lowerName.contains("stiff") -> 120
            (parsed.maxReps != null && parsed.maxReps <= 10) ||
                lowerName.contains("supino") || lowerName.contains("remada") ||
                lowerName.contains("puxada") || lowerName.contains("leg press") ||
                lowerName.contains("hip thrust") -> 90
            else -> 60
        }
    }

    fun parseAlternativeOptions(alternatives: String?): List<String> {
        val raw = alternatives?.trim().orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw
            .split(Regex("""\s*(?:,|;|\||/|\bou\b)\s*""", RegexOption.IGNORE_CASE))
            .map { part ->
                part.trim()
                    .replace(Regex("""^(?i)ou\s+"""), "")
                    .trim()
            }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    fun getSelectableOptions(exercise: WorkoutExercise): List<String> {
        val primary = exercise.name.trim()
        val alts = parseAlternativeOptions(exercise.alternatives)
        if (alts.isEmpty()) return if (primary.isNotBlank()) listOf(primary) else emptyList()
        return (listOf(primary) + alts)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    fun resolveCatalogExercise(optionName: String): com.example.data.model.Exercise? {
        val clean = optionName.trim()
        if (clean.isEmpty()) return null
        val all = com.example.constants.TemplatesAndExercises.ALL_EXERCISES
        all.firstOrNull { it.name.trim().equals(clean, ignoreCase = true) }?.let { return it }

        val cleanLower = clean.lowercase()
        if (cleanLower.contains("terra romeno") &&
            (cleanLower.contains("máquina") || cleanLower.contains("maquina") || cleanLower.contains("articulad") ||
                cleanLower.contains("booty builder") || cleanLower.contains("reverse lunge") || cleanLower.contains("plate-loaded"))
        ) {
            all.firstOrNull { it.id == "pernas_booty_builder_terra_romeno_articulado" }?.let { return it }
        }
        if (cleanLower.contains("booty builder") && cleanLower.contains("reverse lunge")) {
            all.firstOrNull { it.id == "pernas_booty_builder_terra_romeno_articulado" }?.let { return it }
        }

        fun normalizeOption(str: String): String {
            return str.trim().lowercase()
                .replace("(rdl)", "")
                .replace("(torre de placas)", "")
                .replace("(pico 2s)", "")
                .replace("terra romeno com barra", "terra romeno")
                .replace("levantamento terra romeno", "terra romeno")
                .replace(Regex("""leg press 45(?:\s*graus)?\b"""), "leg press 45 graus")
                .replace("panturrilha em pé na máquina", "panturrilha em pé")
                .replace("remada baixa na polia (triângulo)", "remada baixa triângulo")
                .replace("tríceps corda na polia", "tríceps corda polia")
                .replace("encolhimento de ombros com halteres", "encolhimento halteres")
                .replace(Regex("""\b(com|na|no|de|da|do)\b"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        val normTarget = normalizeOption(clean)
        val targetLower = clean.lowercase()
        val targetIsDumbbell = targetLower.contains("halter")
        val targetIsBarbell = targetLower.contains("barra") || targetLower.contains("rdl")
        val targetIsCable = targetLower.contains("polia") || targetLower.contains("cabo") || targetLower.contains("pulley")
        val targetIsSmith = targetLower.contains("smith")
        val targetIsMachine = targetLower.contains("máquina") || targetLower.contains("maquina") ||
            targetLower.contains("articulad") || targetLower.contains("anilha") || targetLower.contains("booty builder")

        return all.firstOrNull { ex ->
            val exLower = ex.name.lowercase()
            val exEquipLower = ex.equipment.lowercase()
            val exIsDumbbell = exLower.contains("halter") || exEquipLower.contains("halter")
            val exIsBarbell = exLower.contains("barra") || exEquipLower.contains("barra")
            val exIsCable = exLower.contains("polia") || exLower.contains("cabo") || exLower.contains("pulley") || exEquipLower.contains("polia")
            val exIsSmith = exLower.contains("smith") || exEquipLower.contains("smith")
            val exIsMachine = exLower.contains("máquina") || exLower.contains("maquina") || exLower.contains("articulad") ||
                exEquipLower.contains("máquina") || exEquipLower.contains("maquina")

            val compatibleEquip = (!targetIsDumbbell || exIsDumbbell) &&
                (!targetIsBarbell || exIsBarbell) &&
                (!targetIsCable || exIsCable) &&
                (!targetIsSmith || exIsSmith) &&
                (!targetIsMachine || exIsMachine)

            compatibleEquip && normalizeOption(ex.name) == normTarget
        }
    }

    fun buildExerciseNotes(tip: String?, alternatives: String?): String {
        val cleanTip = tip?.trim().orEmpty()
        val cleanAlt = alternatives?.trim().orEmpty()
        return when {
            cleanTip.isNotEmpty() && cleanAlt.isNotEmpty() -> "$cleanTip | Alternativa: $cleanAlt"
            cleanTip.isNotEmpty() -> cleanTip
            cleanAlt.isNotEmpty() -> "Alternativa: $cleanAlt"
            else -> ""
        }
    }

    private fun buildProtocolExerciseNotes(ex: ProtocolExercise): String {
        return buildExerciseNotes(ex.tip, ex.alternatives)
    }

    /**
     * Converte um protocolo em um Workout para execução no Player/Sessão.
     */
    fun convertProtocolToWorkout(protocol: WorkoutProtocol): Workout {
        if (protocol.id == "protocol_mobility_recovery" || protocol.category == "MOBILIDADE") {
            return com.example.services.recommendation.RecommendationEngine().createMobilityRecoveryWorkout()
        }
        val workoutExercises = protocol.exercises.mapIndexed { index, ex ->
            val parsed = parseProtocolPrescription(ex.reps)
            val catalogMatch = resolveCatalogExercise(ex.name)
            val inferredEquip = catalogMatch?.equipment?.takeIf { it.isNotBlank() }
                ?: com.example.utils.WeightCalculator.inferEquipment(ex.name)
            val defaultWeight = if (parsed.executionType == "TEMPO") {
                0f
            } else {
                com.example.utils.WeightCalculator.defaultStartingWeightForExercise(ex.name, inferredEquip)
            }
            val safeSetsCount = ex.sets.coerceAtLeast(1)
            val setList = (1..safeSetsCount).map { setIndex ->
                WorkoutSet(
                    id = "set_proto_${protocol.id}_${index}_$setIndex",
                    index = setIndex,
                    reps = parsed.targetRepsForSet,
                    weight = defaultWeight,
                    completed = false,
                    targetRepRange = parsed.rawPrescription,
                    durationSeconds = parsed.targetDurationSeconds
                )
            }
            val resolvedRestSeconds = resolveProtocolRestSeconds(ex, parsed)
            val cleanTip = ex.tip.trim().takeIf { it.isNotEmpty() }
            val cleanAlt = ex.alternatives?.trim()?.takeIf { it.isNotEmpty() }
            WorkoutExercise(
                id = "ex_proto_${protocol.id}_$index",
                exerciseId = catalogMatch?.id ?: "ex_proto_${protocol.id}_$index",
                name = ex.name,
                category = ex.muscleGroup,
                sets = setList,
                restTimeSeconds = resolvedRestSeconds,
                progressionType = "Linear",
                movementPattern = ex.muscleGroup,
                equipment = inferredEquip,
                exerciseType = catalogMatch?.exerciseType?.takeIf { it.isNotBlank() } ?: "Outros",
                executionType = parsed.executionType,
                blockType = if (index < 4) "Principal" else "Acessórios",
                illustrationId = catalogMatch?.illustrationId,
                notes = buildProtocolExerciseNotes(ex),
                repRange = parsed.rawPrescription,
                minReps = parsed.minReps,
                maxReps = parsed.maxReps,
                targetDurationSeconds = parsed.targetDurationSeconds,
                alternatives = cleanAlt,
                tip = cleanTip
            )
        }

        val json = com.example.utils.JsonUtils.serializeWorkoutExercises(workoutExercises)
        return Workout(
            id = "workout_from_protocol_${protocol.id}",
            templateId = "protocol_${protocol.id}",
            name = protocol.name,
            description = "${protocol.description} • ${protocol.frequency}",
            exercisesJson = json,
            createdAt = 1700000000000L
        )
    }
}
