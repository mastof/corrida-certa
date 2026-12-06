package app.corridacerta.dados

import androidx.core.content.edit
import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.time.Duration
import java.time.Instant
import kotlin.math.max

/*
 * Custo real do veículo (ESCOPO M-B). Tudo fica no celular: é dado pessoal
 * e o backend não precisa dele. As contas são puras e testáveis; a tela só
 * mostra o resultado e a conta que levou a ele.
 */

@Serializable
enum class TipoVeiculo(val rotulo: String, val litrosPadrao: Double) {
    Carro("Carro", 40.0),
    Moto("Moto", 12.0),
}

@Serializable
enum class Posse(val rotulo: String) {
    Proprio("Próprio"),
    Financiado("Financiado"),
    Alugado("Alugado"),
}

/** Troca de óleo, pneus, revisão: quanto custa e a cada quantos km. */
@Serializable
data class ItemManutencao(
    val custo: Double? = null,
    val intervaloKm: Int? = null,
    /** Hodômetro na última vez que foi feito (para o lembrete). */
    val ultimoKm: Int? = null,
)

@Serializable
data class Abastecimento(
    /** Data e hora em ISO-8601. */
    val em: String,
    val hodometroKm: Int,
    val litros: Double,
    val precoLitro: Double,
    val tanqueCheio: Boolean = true,
    /** Qual energia foi posta (null = registros antigos, da principal). Litro, m³ ou kWh conforme ela. */
    val energia: String? = null,
)

@Serializable
data class Veiculo(
    val tipo: TipoVeiculo = TipoVeiculo.Carro,
    /** Código do combustível que o veículo usa (o mesmo do backend). */
    val combustivel: String = "GASOLINA",
    val posse: Posse = Posse.Proprio,
    /** Km por litro informado à mão; o calculado pelos abastecimentos tem preferência. */
    val consumoKmL: Double? = null,
    /** Preço por litro informado à mão; vence o do último abastecimento e o dos postos. */
    val precoCombustivel: Double? = null,
    /** Quanto costuma pôr por vez (para o "compensa desviar?"). */
    val litrosPorAbastecimento: Double? = null,
    val oleo: ItemManutencao = ItemManutencao(),
    val pneus: ItemManutencao = ItemManutencao(),
    val revisao: ItemManutencao = ItemManutencao(),
    val aluguelOuParcelaMes: Double? = null,
    val seguroAno: Double? = null,
    val ipvaLicenciamentoAno: Double? = null,
    val celularMes: Double? = null,
    val valorVeiculo: Double? = null,
    /** Quanto o veículo perde de valor por ano, em %. */
    val depreciacaoAnoPct: Double = 10.0,
    /** Km rodados por mês, informado; sem ele, estimado pelos abastecimentos. */
    val kmPorMes: Int? = null,
    /** Hodômetro informado à mão (o maior entre ele e o dos abastecimentos vale). */
    val hodometroKm: Int? = null,
    /** Quando o hodômetro foi informado (ISO-8601), para projetar a quilometragem dos lembretes. */
    val hodometroEm: String? = null,
    /** Já passou pelas etapas de cadastro ao menos uma vez. */
    val cadastrado: Boolean = false,
    /** Plataformas em que a pessoa roda (aparecem no registro de corrida). */
    val plataformas: List<String> = emptyList(),
    /** Regra pessoal: corrida boa paga pelo menos isto por km (dá o sinal no extrato). */
    val minimoPorKm: Double = 2.0,
    /** Apps cujos avisos de corrida concluída o app lê (registro pelas notificações). */
    val appsNotificacao: List<String> = emptyList(),
    /** Outras energias que o veículo usa (flex, GNV, híbrido); a principal é `combustivel`. */
    val outrosCombustiveis: List<String> = emptyList(),
    /** Consumo (km por litro, m³ ou kWh) de cada energia extra. */
    val consumosExtra: Map<String, Double> = emptyMap(),
    /** Preço por litro, m³ ou kWh de cada energia extra. */
    val precosExtra: Map<String, Double> = emptyMap(),
    /** Meta de lucro líquido (o que sobra depois do custo do veículo); null = sem meta. */
    val metaLucro: Double? = null,
    /** Período da meta: Hoje (por dia), Semana ou Mes. */
    val metaPeriodo: Periodo = Periodo.Semana,
    /** Meta de lucro por dia (a semana e o mês saem da conta com os dias que roda). */
    val metaDia: Double? = null,
    /** Dias que roda por semana (para a meta da semana e do mês). */
    val diasPorSemana: Int = 6,
    /** "Valor diferente": semana e mês escritos à mão em vez da conta. */
    val metasSeparadas: Boolean = false,
    val metaSemanaPropria: Double? = null,
    val metaMesPropria: Double? = null,
    val abastecimentos: List<Abastecimento> = emptyList(),
) {
    val litrosParaDesvio: Double get() = litrosPorAbastecimento ?: tipo.litrosPadrao
}

/* ---------------- contas ---------------- */

enum class Origem(val rotulo: String) { Informado("informado"), Abastecimentos("pelos abastecimentos"), Postos("média dos postos perto"), Tarifa("tarifa média de energia") }

data class Valor(val valor: Double, val origem: Origem)

/** Uma linha da conta: "Combustível · R$ 6,09 ÷ 11,5 km/l = R$ 0,53/km". */
data class Parcela(val nome: String, val conta: String, val porKm: Double)

data class CustoPorKm(
    /** Gasto que só existe quando a roda gira: decide corrida e desvio. */
    val variavel: Double?,
    /** Variável + fixos do mês rateados pelos km do mês: o lucro de verdade. */
    val total: Double?,
    val variaveis: List<Parcela>,
    val fixosMes: List<Parcela>,
    val fixosMesTotal: Double,
    val kmMes: Valor?,
    val consumo: Valor?,
    val preco: Valor?,
    /** O que falta preencher para ter o número. */
    val faltando: List<String>,
)

/** Lembrete de manutenção: quanto falta (negativo = atrasado). */
data class Lembrete(val nome: String, val faltamKm: Int, val venceKm: Int = 0)

object Custo {
    private const val DIAS_MINIMOS_PARA_ESTIMAR = 7

    /**
     * Consumo de tanque cheio a tanque cheio: km entre o primeiro e o último
     * tanque cheio ÷ litros postos depois do primeiro até o último (inclusive).
     */
    fun consumoPelosAbastecimentos(lista: List<Abastecimento>): Double? {
        val ordem = lista.sortedBy { it.hodometroKm }
        val cheios = ordem.withIndex().filter { it.value.tanqueCheio }
        if (cheios.size < 2) return null
        val primeiro = cheios.first()
        val ultimo = cheios.last()
        val km = ultimo.value.hodometroKm - primeiro.value.hodometroKm
        val litros = ordem.subList(primeiro.index + 1, ultimo.index + 1).sumOf { it.litros }
        if (km <= 0 || litros <= 0) return null
        return km / litros
    }

    /** Km por mês estimado pelo hodômetro dos abastecimentos (precisa de pelo menos uma semana de dados). */
    fun kmMesPelosAbastecimentos(lista: List<Abastecimento>): Int? {
        if (lista.size < 2) return null
        val ordem = lista.sortedBy { it.em }
        val dias = runCatching { Duration.between(Instant.parse(ordem.first().em), Instant.parse(ordem.last().em)).toHours() / 24.0 }.getOrNull() ?: return null
        if (dias < DIAS_MINIMOS_PARA_ESTIMAR) return null
        val km = ordem.maxOf { it.hodometroKm } - ordem.minOf { it.hodometroKm }
        if (km <= 0) return null
        return (km / dias * 30).toInt()
    }

    fun hodometroAtual(v: Veiculo): Int? =
        listOfNotNull(v.hodometroKm, v.abastecimentos.maxOfOrNull { it.hodometroKm }).maxOrNull()

    /** Abastecimentos (ou recargas) da energia principal. */
    fun daPrincipal(v: Veiculo): List<Abastecimento> = v.abastecimentos.filter { (it.energia ?: v.combustivel) == v.combustivel }

    fun consumo(v: Veiculo): Valor? =
        consumoPelosAbastecimentos(daPrincipal(v))?.let { Valor(it, Origem.Abastecimentos) }
            ?: v.consumoKmL?.takeIf { it > 0 }?.let { Valor(it, Origem.Informado) }

    fun preco(v: Veiculo, mediaDosPostos: Double?): Valor? =
        v.precoCombustivel?.takeIf { it > 0 }?.let { Valor(it, Origem.Informado) }
            ?: daPrincipal(v).maxByOrNull { it.em }?.let { Valor(it.precoLitro, Origem.Abastecimentos) }
            ?: mediaDosPostos?.takeIf { it > 0 && v.combustivel != ELETRICO }?.let { Valor(it, Origem.Postos) }
            ?: (if (v.combustivel == ELETRICO) Valor(Energias.TARIFA_KWH_PADRAO, Origem.Tarifa) else null)

    fun kmMes(v: Veiculo): Valor? =
        v.kmPorMes?.takeIf { it > 0 }?.let { Valor(it.toDouble(), Origem.Informado) }
            ?: kmMesPelosAbastecimentos(v.abastecimentos)?.let { Valor(it.toDouble(), Origem.Abastecimentos) }

    fun calcular(v: Veiculo, mediaDosPostos: Double?): CustoPorKm {
        val faltando = mutableListOf<String>()
        val consumo = consumo(v)
        val preco = preco(v, mediaDosPostos)
        val variaveis = mutableListOf<Parcela>()

        val energia = Energias.de(v.combustivel)
        if (consumo == null) faltando += "consumo (km ${energia.porUnidade})"
        if (preco == null) faltando += "preço ${energia.deArtigo}"
        if (consumo != null && preco != null) {
            variaveis += Parcela(if (energia.eletrico) "Energia" else "Combustível", "R$ ${numero(preco.valor, if (energia.eletrico) 2 else 3)} ÷ ${numero(consumo.valor, 1)} ${energia.consumoUn}", preco.valor / consumo.valor)
        }
        val itens = listOf("Óleo" to v.oleo, "Pneus" to v.pneus, "Revisão" to v.revisao).filter { !(v.soEletrico && it.first == "Óleo") }
        for ((nome, item) in itens) {
            val custo = item.custo ?: continue
            val intervalo = item.intervaloKm?.takeIf { it > 0 } ?: continue
            variaveis += Parcela(nome, "${reais(custo)} ÷ ${milhar(intervalo)} km", custo / intervalo)
        }

        val fixos = mutableListOf<Parcela>()
        fun mes(nome: String, valorMes: Double?, conta: String) { if (valorMes != null && valorMes > 0) fixos += Parcela(nome, conta, valorMes) }
        if (v.posse != Posse.Proprio) mes(if (v.posse == Posse.Alugado) "Aluguel" else "Parcela", v.aluguelOuParcelaMes, "por mês")
        mes("Seguro", v.seguroAno?.div(12), v.seguroAno?.let { "${reais(it)} por ano ÷ 12" } ?: "")
        mes("IPVA e licenciamento", v.ipvaLicenciamentoAno?.div(12), v.ipvaLicenciamentoAno?.let { "${reais(it)} por ano ÷ 12" } ?: "")
        mes("Plano de celular", v.celularMes, "por mês")
        if (v.posse != Posse.Alugado && v.valorVeiculo != null && v.depreciacaoAnoPct > 0) {
            mes("Depreciação", v.valorVeiculo * v.depreciacaoAnoPct / 100 / 12, "${numero(v.depreciacaoAnoPct, 0)}% de ${reais(v.valorVeiculo)} por ano ÷ 12")
        }
        val fixosMesTotal = fixos.sumOf { it.porKm }

        val variavel = if (consumo != null && preco != null) variaveis.sumOf { it.porKm } else null
        val kmMes = kmMes(v)
        if (fixos.isNotEmpty() && kmMes == null) faltando += "km rodados por mês"
        val total = variavel?.let { it + if (kmMes != null) fixosMesTotal / kmMes.valor else 0.0 }
            ?.takeIf { fixos.isEmpty() || kmMes != null }

        return CustoPorKm(variavel, total, variaveis, fixos, fixosMesTotal, kmMes, consumo, preco, faltando)
    }

    /**
     * Hodômetro estimado hoje: a última leitura (à mão ou do abastecimento) mais
     * os km por mês proporcionais aos dias desde ela. Sem km por mês, a leitura.
     */
    fun hodometroProjetado(v: Veiculo, agora: Instant): Int? {
        val leituras = buildList {
            if (v.hodometroKm != null) add(v.hodometroKm to (v.hodometroEm?.let { runCatching { Instant.parse(it) }.getOrNull() }))
            v.abastecimentos.forEach { add(it.hodometroKm to runCatching { Instant.parse(it.em) }.getOrNull()) }
        }
        val (km, quando) = leituras.maxByOrNull { it.first } ?: return null
        val porMes = kmMes(v)?.valor ?: return km
        if (quando == null || quando.isAfter(agora)) return km
        val dias = Duration.between(quando, agora).toHours() / 24.0
        return km + (porMes / 30 * dias).toInt()
    }

    fun lembretes(v: Veiculo, hodometro: Int? = hodometroAtual(v)): List<Lembrete> {
        val atual = hodometro ?: return emptyList()
        return listOf("Troca de óleo" to v.oleo, "Pneus" to v.pneus, "Revisão" to v.revisao).filter { !(v.soEletrico && it.first == "Troca de óleo") }.mapNotNull { (nome, item) ->
            val ultimo = item.ultimoKm ?: return@mapNotNull null
            val intervalo = item.intervaloKm?.takeIf { it > 0 } ?: return@mapNotNull null
            Lembrete(nome, ultimo + intervalo - atual, ultimo + intervalo)
        }.sortedBy { it.faltamKm }
    }

    /** Mediana dos preços dos postos perto (ignora os que não têm preço). */
    fun mediana(precos: List<Double>): Double? {
        val o = precos.filter { it > 0 }.sorted()
        if (o.isEmpty()) return null
        return if (o.size % 2 == 1) o[o.size / 2] else (o[o.size / 2 - 1] + o[o.size / 2]) / 2
    }

    /**
     * "Compensa desviar?": quanto economiza no abastecimento menos quanto custa
     * rodar o desvio (ida e volta a mais, pelo custo variável por km).
     */
    fun desvio(precoAqui: Double, precoReferencia: Double, litros: Double, kmAMais: Double, custoVariavelKm: Double): Desvio {
        val economia = (precoReferencia - precoAqui) * litros
        val custo = max(0.0, kmAMais) * custoVariavelKm
        return Desvio(economia, custo, economia - custo)
    }
}

data class Desvio(val economia: Double, val custoDoDesvio: Double, val saldo: Double) {
    val compensa: Boolean get() = saldo > 0.5 // menos de 50 centavos não vale a volta
}

/**
 * Valores comuns por tipo, para o custo aparecer em poucos minutos. Só
 * preenche o que está vazio; a pessoa troca pelos seus.
 */
object Sugestoes {
    fun consumo(tipo: TipoVeiculo, combustivel: String): Double = when (tipo) {
        TipoVeiculo.Moto -> when (combustivel) { "ETANOL" -> 28.0; ELETRICO -> 25.0; else -> 38.0 }
        TipoVeiculo.Carro -> when (combustivel) {
            ELETRICO -> 6.5
            "ETANOL" -> 8.0
            "GNV" -> 13.0
            "DIESEL", "DIESEL_S10" -> 12.0
            else -> 11.0
        }
    }

    fun aplicar(v: Veiculo): Veiculo {
        val carro = v.tipo == TipoVeiculo.Carro
        fun ItemManutencao.ou(custo: Double, intervalo: Int) = copy(custo = this.custo ?: custo, intervaloKm = intervaloKm ?: intervalo)
        return v.copy(
            consumoKmL = v.consumoKmL ?: consumo(v.tipo, v.combustivel),
            consumosExtra = v.outrosCombustiveis.associateWith { v.consumosExtra[it] ?: consumo(v.tipo, it) },
            // elétrico não tem troca de óleo e a revisão é mais espaçada
            oleo = when { v.soEletrico -> v.oleo; carro -> v.oleo.ou(250.0, 10_000); else -> v.oleo.ou(60.0, 3_000) },
            pneus = if (carro) v.pneus.ou(1_600.0, 40_000) else v.pneus.ou(500.0, 15_000),
            revisao = when { v.soEletrico && carro -> v.revisao.ou(400.0, 20_000); v.soEletrico -> v.revisao.ou(150.0, 10_000); carro -> v.revisao.ou(600.0, 10_000); else -> v.revisao.ou(250.0, 6_000) },
            kmPorMes = v.kmPorMes ?: if (carro) 4_000 else 3_000,
            // a depreciação não tem "vazio" (10% é o padrão): a da moto só entra no cadastro, nunca por cima da escolhida
            depreciacaoAnoPct = if (!v.cadastrado && v.depreciacaoAnoPct == 10.0 && !carro) 12.0 else v.depreciacaoAnoPct,
        )
    }
}

/* formatação local para as contas (vírgula decimal, milhar com ponto) */
private val ptBR = java.util.Locale.forLanguageTag("pt-BR")
internal fun reais(v: Double): String = app.corridacerta.util.reais(v)
internal fun numero(v: Double, casas: Int): String =
    java.text.DecimalFormat(if (casas == 0) "#,##0" else "#,##0." + "0".repeat(casas), java.text.DecimalFormatSymbols(ptBR)).format(v)
internal fun milhar(v: Int): String = numero(v.toDouble(), 0)

/** Custo por km usado no extrato: o total (com os custos do mês) ou, sem ele, o de rodar. */
fun Custo.paraExtrato(v: Veiculo, mediaDosPostos: Double?): Double? = calcular(v, mediaDosPostos).let { it.total ?: it.variavel }

/** Corrida sem aplicativo: cliente próprio, combinado por fora. */
const val PARTICULAR = "Particular"

val PLATAFORMAS = listOf("Uber", "99", "99 Entregador", "inDrive", "iFood", "Lalamove", "Loggi", PARTICULAR)

/* ---------------- guarda no celular ---------------- */

interface GuardaVeiculo {
    fun ler(): Veiculo?
    fun salvar(v: Veiculo)
}

class GuardaVeiculoPreferencias(contexto: Context) : GuardaVeiculo {
    private val prefs = contexto.getSharedPreferences("veiculo", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    override fun ler(): Veiculo? = prefs.getString("v1", null)?.let { runCatching { json.decodeFromString(Veiculo.serializer(), it) }.getOrNull() }

    override fun salvar(v: Veiculo) {
        prefs.edit { putString("v1", json.encodeToString(Veiculo.serializer(), v)) }
    }
}

class GuardaVeiculoNaMemoria(private var v: Veiculo? = null) : GuardaVeiculo {
    override fun ler() = v
    override fun salvar(v: Veiculo) { this.v = v }
}

private val jsonVeiculo = Json { ignoreUnknownKeys = true; encodeDefaults = false }

/** O veículo como vai para a conta (PUT /v1/me/vehicle). */
fun veiculoParaJson(v: Veiculo) = jsonVeiculo.encodeToJsonElement(Veiculo.serializer(), v).jsonObject

/**
 * Guarda no celular e manda para a conta (para voltar ao trocar de celular).
 * O envio é do WorkManager ([EnviarVeiculo]): espera a pessoa parar de
 * digitar, sobrevive a girar o celular e tenta de novo sem internet.
 * [agendarEnvio] agenda esse envio (nos testes, qualquer coisa).
 */
class GuardaVeiculoSincronizada(
    private val local: GuardaVeiculo,
    private val api: ApiConta,
    private val conta: ContaRepositorio,
    private val agendarEnvio: () -> Unit,
) : GuardaVeiculo {

    override fun ler(): Veiculo? = local.ler()

    override fun salvar(v: Veiculo) {
        local.salvar(v)
        if (conta.temConta) agendarEnvio()
    }

    /** Depois de entrar: traz a configuração da conta, se houver. */
    suspend fun baixar(): Veiculo? {
        val remoto = runCatching { api.lerVeiculo(conta.garantirToken()) }.getOrNull() ?: return null
        val v = runCatching { jsonVeiculo.decodeFromJsonElement(Veiculo.serializer(), remoto) }.getOrNull() ?: return null
        local.salvar(v)
        return v
    }
}
