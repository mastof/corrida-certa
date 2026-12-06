package app.corridacerta.dados

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Um turno: quando a pessoa ficou online. `fim` nulo = turno aberto agora. */
@Serializable
data class Turno(val inicio: String, val fim: String? = null)

/** Uma linha do "por plataforma". */
data class PorPlataforma(val plataforma: String, val quantidade: Int, val recebido: Double, val sobra: Double)

/** Como está a meta: quanto sobrou, quanto falta e a fração feita (0 a 1). */
data class SituacaoMeta(val alvo: Double, val feito: Double) {
    val falta: Double get() = (alvo - feito).coerceAtLeast(0.0)
    val fracao: Double get() = if (alvo <= 0) 1.0 else (feito / alvo).coerceIn(0.0, 1.0)
    val batida: Boolean get() = feito >= alvo
}

/** Ganhos e metas (M-C): tudo sai do extrato de corridas e do custo por km do veículo. */
object Ganhos {
    fun porPlataforma(lista: List<Corrida>, custoKm: Double): List<PorPlataforma> =
        lista.groupBy { it.platform }
            .map { (p, cs) -> PorPlataforma(p, cs.size, cs.sumOf { it.amount }, cs.sumOf { Extrato.sobra(it, custoKm) }) }
            .sortedByDescending { it.recebido }

    fun meta(alvo: Double?, sobra: Double): SituacaoMeta? = alvo?.takeIf { it > 0 }?.let { SituacaoMeta(it, sobra) }

    /** Minutos online dentro de [de, ate): soma o pedaço de cada turno que cai no período; turno aberto conta até `agora`. */
    fun minutosOnline(turnos: List<Turno>, de: Instant, ate: Instant, agora: Instant): Int {
        var total = 0L
        for (t in turnos) {
            val ini = runCatching { Instant.parse(t.inicio) }.getOrNull() ?: continue
            val fim = t.fim?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: agora
            val a = maxOf(ini, de)
            val b = minOf(fim, ate)
            if (b.isAfter(a)) total += Duration.between(a, b).toMinutes()
        }
        return total.toInt()
    }

    /** Sobra por hora online (mais honesto que por hora de corrida: conta o tempo esperando chamada). */
    fun sobraPorHoraOnline(sobra: Double, minutosOnline: Int): Double? = minutosOnline.takeIf { it >= 1 }?.let { sobra / (it / 60.0) }

    /**
     * CSV para planilha brasileira: separador ";" e vírgula decimal, uma corrida por linha
     * e o total no fim. Abre direto no Excel e no Google Planilhas.
     */
    fun csv(lista: List<Corrida>, custoKm: Double, fuso: ZoneId): String {
        val dec = DecimalFormat("0.00", DecimalFormatSymbols(Locale.forLanguageTag("pt-BR")))
        val km = DecimalFormat("0.0", DecimalFormatSymbols(Locale.forLanguageTag("pt-BR")))
        val dia = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(fuso)
        val hora = DateTimeFormatter.ofPattern("HH:mm").withZone(fuso)
        fun campo(s: String) = if (s.any { it == ';' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val linhas = mutableListOf("data;hora;plataforma;recebido;km da corrida;km até o embarque;minutos;custo do veículo;sobrou;origem")
        lista.mapNotNull { c -> runCatching { Instant.parse(c.startedAt) }.getOrNull()?.let { it to c } }
            .sortedBy { it.first }
            .forEach { (quando, c) ->
                linhas += listOf(
                    dia.format(quando), hora.format(quando), campo(c.platform), dec.format(c.amount),
                    km.format(c.distanceKm), km.format(c.pickupKm), c.minutes?.toString() ?: "",
                    dec.format(Extrato.custo(c, custoKm)), dec.format(Extrato.sobra(c, custoKm)), c.origin,
                ).joinToString(";")
            }
        val r = Extrato.resumo(lista, custoKm)
        linhas += listOf("total", "", app.corridacerta.util.plural(r.quantidade, "corrida", "corridas"), dec.format(r.recebido), km.format(lista.sumOf { it.distanceKm }),
            km.format(lista.sumOf { it.pickupKm }), r.minutos.toString(), dec.format(r.custo), dec.format(r.sobra), "").joinToString(";")
        return linhas.joinToString("\r\n", postfix = "\r\n")
    }
}

/* ---------------- turnos: ficam só no celular ---------------- */

interface GuardaTurnos {
    fun ler(): List<Turno>
    fun salvar(lista: List<Turno>)

    fun aberto(): Turno? = ler().lastOrNull { it.fim == null }

    fun iniciar(agora: Instant) {
        if (aberto() != null) return
        // guarda uns 120 dias: o suficiente para o mês e a comparação com o anterior
        val corte = agora.minus(Duration.ofDays(120))
        salvar(ler().filter { t -> runCatching { Instant.parse(t.fim ?: t.inicio) }.getOrNull()?.isAfter(corte) != false } + Turno(agora.toString()))
    }

    fun encerrar(agora: Instant) {
        salvar(ler().map { if (it.fim == null) it.copy(fim = agora.toString()) else it })
    }
}

class GuardaTurnosPreferencias(contexto: Context) : GuardaTurnos {
    private val prefs = contexto.applicationContext.getSharedPreferences("turnos", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serial = ListSerializer(Turno.serializer())

    override fun ler(): List<Turno> =
        prefs.getString("lista", null)?.let { runCatching { json.decodeFromString(serial, it) }.getOrNull() } ?: emptyList()

    override fun salvar(lista: List<Turno>) {
        prefs.edit { putString("lista", json.encodeToString(serial, lista)) }
    }
}

class GuardaTurnosNaMemoria(private var lista: List<Turno> = emptyList()) : GuardaTurnos {
    override fun ler() = lista
    override fun salvar(lista: List<Turno>) { this.lista = lista }
}
