package app.corridacerta.dados

/** Código da energia elétrica (não existe no backend: não há preço de posto para ela). */
const val ELETRICO = "ELETRICO"

/**
 * O que o veículo usa para andar, com a unidade certa de cada um: litro para
 * gasolina, etanol e diesel, metro cúbico para GNV e kWh para o elétrico.
 */
data class Energia(
    val codigo: String,
    val curto: String,
    /** "l", "m³" ou "kWh". */
    val unidade: String,
    /** "da gasolina", "do GNV", "da energia": depois de "preço". */
    val deArtigo: String,
) {
    /** "km/l", "km/m³", "km/kWh". */
    val consumoUn: String get() = "km/$unidade"
    /** "L", "m³", "kWh": quantidade abastecida. */
    val quantidadeUn: String get() = if (unidade == "l") "L" else unidade
    /** "por litro", "por m³", "por kWh". */
    val porUnidade: String get() = "por " + if (unidade == "l") "litro" else unidade
    /** Tem preço nos postos (o elétrico não: não há fonte de eletropostos). */
    val temPosto: Boolean get() = codigo != ELETRICO
    val eletrico: Boolean get() = codigo == ELETRICO
}

object Energias {
    val TODAS = listOf(
        Energia("GASOLINA", "Gasolina", "l", "da gasolina"),
        Energia("ETANOL", "Etanol", "l", "do etanol"),
        Energia("DIESEL_S10", "Diesel S10", "l", "do diesel S10"),
        Energia("DIESEL", "Diesel", "l", "do diesel"),
        Energia("GNV", "GNV", "m³", "do GNV"),
        Energia(ELETRICO, "Elétrico", "kWh", "da energia"),
    )

    fun de(codigo: String): Energia = TODAS.firstOrNull { it.codigo == codigo } ?: TODAS.first()

    /** Tarifa média para começar quando a pessoa ainda não disse quanto paga o kWh. */
    const val TARIFA_KWH_PADRAO = 0.95
}

/** Tudo que o veículo usa, a principal primeiro (é ela que entra no custo por km). */
val Veiculo.combustiveis: List<String> get() = (listOf(combustivel) + outrosCombustiveis).distinct()

/** Só elétrico: sem troca de óleo e sem preço de posto. */
val Veiculo.soEletrico: Boolean get() = combustiveis == listOf(ELETRICO)

/**
 * Marca ou desmarca uma energia. Sempre fica pelo menos uma. Se a principal
 * sai, a próxima marcada vira principal e leva o consumo e o preço que tinha.
 */
fun Veiculo.alternarEnergia(codigo: String): Veiculo {
    val marcadas = combustiveis
    return when {
        codigo !in marcadas -> copy(outrosCombustiveis = outrosCombustiveis + codigo)
        marcadas.size == 1 -> this
        codigo == combustivel -> {
            val nova = outrosCombustiveis.first()
            copy(
                combustivel = nova,
                outrosCombustiveis = outrosCombustiveis.drop(1),
                consumoKmL = consumosExtra[nova],
                precoCombustivel = precosExtra[nova],
                consumosExtra = consumosExtra - nova,
                precosExtra = precosExtra - nova,
            )
        }
        else -> copy(outrosCombustiveis = outrosCombustiveis - codigo, consumosExtra = consumosExtra - codigo, precosExtra = precosExtra - codigo)
    }
}

/** Troca qual energia entra no custo por km, sem perder os números de nenhuma. */
fun Veiculo.tornarPrincipal(codigo: String): Veiculo {
    if (codigo == combustivel || codigo !in outrosCombustiveis) return this
    val antiga = combustivel
    return copy(
        combustivel = codigo,
        outrosCombustiveis = listOf(antiga) + (outrosCombustiveis - codigo),
        consumoKmL = consumosExtra[codigo],
        precoCombustivel = precosExtra[codigo],
        consumosExtra = (consumosExtra - codigo).let { m -> consumoKmL?.let { m + (antiga to it) } ?: m },
        precosExtra = (precosExtra - codigo).let { m -> precoCombustivel?.let { m + (antiga to it) } ?: m },
    )
}

/** Custo de rodar com uma das energias extras (só combustível/energia, sem manutenção). */
fun Custo.energiaPorKm(v: Veiculo, codigo: String): Double? {
    val consumo = v.consumosExtra[codigo]?.takeIf { it > 0 } ?: return null
    val preco = v.precosExtra[codigo]?.takeIf { it > 0 } ?: (if (codigo == ELETRICO) Energias.TARIFA_KWH_PADRAO else return null)
    return preco / consumo
}
