package app.corridacerta.dados

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Uma linha do "dia a dia" do relatório. */
data class DiaDoMes(val dia: LocalDate, val corridas: Int, val recebido: Double, val custo: Double, val sobra: Double, val km: Double)

/**
 * Tudo que vai no PDF do mês, já calculado: o desenho (PdfMes) só escreve.
 * Fica separado para poder ser testado sem Android.
 */
data class RelatorioMes(
    val mes: YearMonth,
    val titulo: String,
    val geradoEm: String,
    val resumo: Resumo,
    val custoKm: Double?,
    val minutosOnline: Int,
    val sobraPorHoraOnline: Double?,
    val meta: SituacaoMeta?,
    val plataformas: List<PorPlataforma>,
    val dias: List<DiaDoMes>,
    val corridas: List<Corrida>,
)

object Relatorio {
    private val ptBR = Locale.forLanguageTag("pt-BR")

    /** "dezembro de 2026" (mês por extenso, minúsculo como se escreve em português). */
    fun nomeDoMes(m: YearMonth): String = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", ptBR).format(m)

    fun montar(
        corridasDoMes: List<Corrida>,
        custoKm: Double?,
        turnos: List<Turno>,
        mes: YearMonth,
        fuso: ZoneId,
        metaLucro: Double?,
        metaPeriodo: Periodo,
        agora: Instant = Instant.now(),
    ): RelatorioMes {
        val custo = custoKm ?: 0.0
        val de = mes.atDay(1).atStartOfDay(fuso).toInstant()
        val ate = mes.plusMonths(1).atDay(1).atStartOfDay(fuso).toInstant()
        val noMes = corridasDoMes.filter { c -> runCatching { Instant.parse(c.startedAt) }.getOrNull()?.let { !it.isBefore(de) && it.isBefore(ate) } == true }
            .sortedBy { it.startedAt }
        val r = Extrato.resumo(noMes, custo)
        val online = Ganhos.minutosOnline(turnos, de, minOf(ate, agora), agora)
        val dias = noMes.groupBy { Instant.parse(it.startedAt).atZone(fuso).toLocalDate() }
            .map { (d, cs) ->
                val rr = Extrato.resumo(cs, custo)
                DiaDoMes(d, cs.size, rr.recebido, rr.custo, rr.sobra, rr.kmTotal)
            }
            .sortedBy { it.dia }
        return RelatorioMes(
            mes = mes,
            titulo = "Ganhos de ${nomeDoMes(mes)}",
            geradoEm = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", ptBR).withZone(fuso).format(agora),
            resumo = r,
            custoKm = custoKm,
            minutosOnline = online,
            sobraPorHoraOnline = Ganhos.sobraPorHoraOnline(if (custoKm != null) r.sobra else r.recebido, online),
            // só a meta mensal faz sentido num relatório do mês
            meta = if (metaPeriodo == Periodo.Mes) Ganhos.meta(metaLucro, r.sobra) else null,
            plataformas = Ganhos.porPlataforma(noMes, custo),
            dias = dias,
            corridas = noMes,
        )
    }

    /** Nome do arquivo sugerido: corrida-certa-2026-12.pdf */
    fun nomeDoArquivo(m: YearMonth, extensao: String) = "corrida-certa-$m.$extensao"
}
