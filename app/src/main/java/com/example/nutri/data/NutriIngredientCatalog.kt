package com.example.nutri.data

import com.example.nutri.models.BaseIngredientDef
import com.example.nutri.models.FoodItem
import com.example.nutri.models.ShoppingAisle
import java.text.Normalizer
import java.util.Locale

/**
 * Catalogo oficial de ingredientes base do MAX NUTRI para controle "Sem Estoque"
 * e conversao pratica de mercado (peso pronto/cozido -> peso cru / unidades comerciais).
 */
object NutriIngredientCatalog {

    const val ING_FRANGO = "ing_frango"
    const val ING_PATINHO = "ing_patinho"
    const val ING_BIFE_PA = "ing_bife_pa"
    const val ING_TILAPIA = "ing_tilapia"
    const val ING_ATUM = "ing_atum"
    const val ING_OVOS = "ing_ovos"
    const val ING_MUCARELA = "ing_mucarela"
    const val ING_BEBIDA_LACTEA = "ing_bebida_lactea"
    const val ING_LEITE_DESNATADO = "ing_leite_desnatado"
    const val ING_LEITE_INTEGRAL = "ing_leite_integral"
    const val ING_WHEY = "ing_whey"
    const val ING_ARROZ = "ing_arroz"
    const val ING_FEIJAO = "ing_feijao"
    const val ING_CUSCUZ = "ing_cuscuz"
    const val ING_TAPIOCA = "ing_tapioca"
    const val ING_AVEIA = "ing_aveia"
    const val ING_PASTA_AMENDOIM = "ing_pasta_amendoim"
    const val ING_AZEITE = "ing_azeite"
    const val ING_PAO_CASEIRO = "ing_pao_caseiro"
    const val ING_BANANA = "ing_banana"
    const val ING_BATATA = "ing_batata"
    const val ING_MANDIOCA = "ing_mandioca"
    const val ING_SALADA_LEGUMES = "ing_salada_legumes"

    val allIngredients: List<BaseIngredientDef> = listOf(
        // ACOUGUE & PEIXARIA (peso cozido -> cru ~1.30-1.35x)
        BaseIngredientDef(
            id = ING_FRANGO,
            displayName = "Peito de Frango",
            aisle = ShoppingAisle.BUTCHER_FISH,
            cookedToRawFactor = 1.35,
            conversionNote = "peso cru p/ compra (fator 1,35x)",
            defaultRestockAmount = 2000.0
        ),
        BaseIngredientDef(
            id = ING_PATINHO,
            displayName = "Patinho / Musculo magro",
            aisle = ShoppingAisle.BUTCHER_FISH,
            cookedToRawFactor = 1.35,
            conversionNote = "peso cru p/ compra (fator 1,35x)",
            defaultRestockAmount = 1000.0
        ),
        BaseIngredientDef(
            id = ING_BIFE_PA,
            displayName = "Bife de Pa sem osso",
            aisle = ShoppingAisle.BUTCHER_FISH,
            cookedToRawFactor = 1.35,
            conversionNote = "peso cru p/ compra (fator 1,35x)",
            defaultRestockAmount = 1000.0
        ),
        BaseIngredientDef(
            id = ING_TILAPIA,
            displayName = "File de Tilapia / Merluza",
            aisle = ShoppingAisle.BUTCHER_FISH,
            cookedToRawFactor = 1.30,
            conversionNote = "peso cru p/ compra (fator 1,30x)",
            defaultRestockAmount = 800.0
        ),

        // FRIOS, OVOS & LATICINIOS
        BaseIngredientDef(
            id = ING_OVOS,
            displayName = "Ovos Inteiros",
            aisle = ShoppingAisle.DAIRY_EGGS,
            cookedToRawFactor = 1.0,
            conversionNote = "base 50g por unidade",
            commercialUnitName = "un",
            commercialUnitSize = 50.0,
            defaultRestockAmount = 1500.0 // 30 un (1 pente)
        ),
        BaseIngredientDef(
            id = ING_MUCARELA,
            displayName = "Queijo Mucarela",
            aisle = ShoppingAisle.DAIRY_EGGS,
            cookedToRawFactor = 1.0,
            conversionNote = "fatiada ou peca",
            defaultRestockAmount = 400.0
        ),
        BaseIngredientDef(
            id = ING_BEBIDA_LACTEA,
            displayName = "Bebida Lactea Italac Whey 15g",
            aisle = ShoppingAisle.DAIRY_EGGS,
            cookedToRawFactor = 1.0,
            conversionNote = "caixinhas prontas 250 ml",
            commercialUnitName = "caixinha",
            commercialUnitSize = 250.0,
            unitMeasureLabel = "ml",
            defaultRestockAmount = 2500.0 // 10 caixinhas
        ),
        BaseIngredientDef(
            id = ING_LEITE_DESNATADO,
            displayName = "Leite em Po Desnatado",
            aisle = ShoppingAisle.DAIRY_EGGS,
            cookedToRawFactor = 1.0,
            conversionNote = "pacotes ou latas de 300g",
            commercialUnitName = "pacote 300g",
            commercialUnitSize = 300.0,
            defaultRestockAmount = 300.0
        ),
        BaseIngredientDef(
            id = ING_LEITE_INTEGRAL,
            displayName = "Leite em Po Integral",
            aisle = ShoppingAisle.DAIRY_EGGS,
            cookedToRawFactor = 1.0,
            conversionNote = "pacotes ou latas de 400g",
            commercialUnitName = "pacote 400g",
            commercialUnitSize = 400.0,
            defaultRestockAmount = 400.0
        ),

        // MERCEARIA & GRAOS
        BaseIngredientDef(
            id = ING_ATUM,
            displayName = "Atum Solido ao Natural",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 1.0,
            conversionNote = "latas de 120g drenado",
            commercialUnitName = "lata",
            commercialUnitSize = 120.0,
            defaultRestockAmount = 480.0 // 4 latas
        ),
        BaseIngredientDef(
            id = ING_WHEY,
            displayName = "Whey Protein Concentrado",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 1.0,
            conversionNote = "refil/pote 900g",
            commercialUnitName = "pote 900g",
            commercialUnitSize = 900.0,
            defaultRestockAmount = 900.0
        ),
        BaseIngredientDef(
            id = ING_ARROZ,
            displayName = "Arroz Branco",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 0.40, // 250g cozido = 100g cru (fator coccao 2.5x)
            conversionNote = "grao seco (rende 2,5x cozido)",
            defaultRestockAmount = 2000.0
        ),
        BaseIngredientDef(
            id = ING_FEIJAO,
            displayName = "Feijao Carioca",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 0.40, // fator coccao 2.5x
            conversionNote = "grao seco (rende 2,5x cozido)",
            defaultRestockAmount = 1000.0
        ),
        BaseIngredientDef(
            id = ING_CUSCUZ,
            displayName = "Flocao de Milho (Cuscuz)",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 0.455, // fator coccao 2.2x
            conversionNote = "flocao seco (pacotes 500g)",
            commercialUnitName = "pacote 500g",
            commercialUnitSize = 500.0,
            defaultRestockAmount = 500.0
        ),
        BaseIngredientDef(
            id = ING_TAPIOCA,
            displayName = "Goma de Tapioca",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 1.0,
            conversionNote = "pacotes 500g",
            commercialUnitName = "pacote 500g",
            commercialUnitSize = 500.0,
            defaultRestockAmount = 500.0
        ),
        BaseIngredientDef(
            id = ING_AVEIA,
            displayName = "Aveia em Flocos",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 1.0,
            conversionNote = "caixas ou pacotes",
            defaultRestockAmount = 500.0
        ),
        BaseIngredientDef(
            id = ING_PASTA_AMENDOIM,
            displayName = "Pasta de Amendoim Integral",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 1.0,
            conversionNote = "potes 500g",
            commercialUnitName = "pote 500g",
            commercialUnitSize = 500.0,
            defaultRestockAmount = 500.0
        ),
        BaseIngredientDef(
            id = ING_AZEITE,
            displayName = "Azeite Extra Virgem",
            aisle = ShoppingAisle.GROCERY_GRAINS,
            cookedToRawFactor = 1.0,
            conversionNote = "frasco 500 ml",
            unitMeasureLabel = "ml",
            defaultRestockAmount = 500.0
        ),

        // HORTIFRUTI & PERECIVEIS (reposicao semanal)
        BaseIngredientDef(
            id = ING_PAO_CASEIRO,
            displayName = "Pao Caseiro / Forma",
            aisle = ShoppingAisle.PRODUCE_WEEKLY,
            cookedToRawFactor = 1.0,
            conversionNote = "reposicao semanal (pacotes 500g)",
            commercialUnitName = "pacote 500g",
            commercialUnitSize = 500.0,
            defaultRestockAmount = 500.0,
            isWeeklyPerishable = true
        ),
        BaseIngredientDef(
            id = ING_BANANA,
            displayName = "Banana Prata",
            aisle = ShoppingAisle.PRODUCE_WEEKLY,
            cookedToRawFactor = 1.25,
            conversionNote = "com casca (reposicao semanal)",
            commercialUnitName = "un",
            commercialUnitSize = 90.0,
            defaultRestockAmount = 1000.0,
            isWeeklyPerishable = true
        ),
        BaseIngredientDef(
            id = ING_BATATA,
            displayName = "Batata Inglesa",
            aisle = ShoppingAisle.PRODUCE_WEEKLY,
            cookedToRawFactor = 1.15,
            conversionNote = "peso cru com casca",
            defaultRestockAmount = 1000.0,
            isWeeklyPerishable = true
        ),
        BaseIngredientDef(
            id = ING_MANDIOCA,
            displayName = "Mandioca",
            aisle = ShoppingAisle.PRODUCE_WEEKLY,
            cookedToRawFactor = 1.20,
            conversionNote = "peso cru",
            defaultRestockAmount = 1000.0,
            isWeeklyPerishable = true
        ),
        BaseIngredientDef(
            id = ING_SALADA_LEGUMES,
            displayName = "Salada Verde e Legumes",
            aisle = ShoppingAisle.PRODUCE_WEEKLY,
            cookedToRawFactor = 1.0,
            conversionNote = "folhas e legumes frescos (reposicao semanal)",
            defaultRestockAmount = 700.0,
            isWeeklyPerishable = true
        )
    )

    private val byIdMap: Map<String, BaseIngredientDef> = allIngredients.associateBy { it.id }

    fun findById(id: String): BaseIngredientDef? = byIdMap[id]

    fun displayNameFor(id: String): String = byIdMap[id]?.displayName ?: id

    /**
     * Mapeia qualquer FoodItem das fichas (incluindo itens dinamicos de leite em po ou substituicoes)
     * para o ingrediente base correspondente.
     */
    fun resolveBaseIngredientId(item: FoodItem): String? {
        val norm = normalize(item.name)
        return when {
            norm.contains("cafe preto") -> null
            norm.contains("leite em po desnatado") -> ING_LEITE_DESNATADO
            norm.contains("leite em po integral") -> ING_LEITE_INTEGRAL
            norm.contains("italac") || norm.contains("bebida lactea") -> ING_BEBIDA_LACTEA
            norm.contains("whey") -> ING_WHEY
            norm.contains("frango") -> ING_FRANGO
            norm.contains("patinho") || norm.contains("musculo") -> ING_PATINHO
            norm.contains("bife de pa") -> ING_BIFE_PA
            norm.contains("tilapia") || norm.contains("merluza") -> ING_TILAPIA
            norm.contains("atum") -> ING_ATUM
            norm.contains("ovo") -> ING_OVOS
            norm.contains("mucarela") -> ING_MUCARELA
            norm.contains("arroz") -> ING_ARROZ
            norm.contains("feijao") -> ING_FEIJAO
            norm.contains("cuscuz") || norm.contains("flocao") -> ING_CUSCUZ
            norm.contains("tapioca") -> ING_TAPIOCA
            norm.contains("aveia") -> ING_AVEIA
            norm.contains("pasta de amendoim") || norm.contains("amendoim") -> ING_PASTA_AMENDOIM
            norm.contains("pao") -> ING_PAO_CASEIRO
            norm.contains("banana") -> ING_BANANA
            norm.contains("batata") -> ING_BATATA
            norm.contains("mandioca") -> ING_MANDIOCA
            norm.contains("azeite") -> ING_AZEITE
            norm.contains("salada") || norm.contains("legumes") -> ING_SALADA_LEGUMES
            else -> null
        }
    }

    /**
     * Lista enxuta de ingredientes chave para atalhos rapidos de "Sem Estoque".
     */
    val quickStockToggleIds: List<String> = listOf(
        ING_FRANGO,
        ING_PATINHO,
        ING_BIFE_PA,
        ING_TILAPIA,
        ING_ATUM,
        ING_OVOS,
        ING_MUCARELA,
        ING_BEBIDA_LACTEA,
        ING_LEITE_DESNATADO,
        ING_LEITE_INTEGRAL,
        ING_WHEY,
        ING_ARROZ,
        ING_CUSCUZ,
        ING_TAPIOCA,
        ING_AVEIA,
        ING_PAO_CASEIRO,
        ING_PASTA_AMENDOIM
    )

    internal fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(Locale.US), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}
