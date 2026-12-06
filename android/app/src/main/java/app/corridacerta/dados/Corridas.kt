package app.corridacerta.dados

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Uma corrida do extrato (backend/src/services/corridas.ts). Valores em reais e km. */
@Serializable
data class Corrida(
    val id: String,
    val startedAt: String,
    val platform: String,
    val amount: Double,
    val distanceKm: Double,
    val pickupKm: Double = 0.0,
    val minutes: Int? = null,
    /** manual, notificacao, tela ou importada. */
    val origin: String = "manual",
) {
    val kmTotal: Double get() = distanceKm + pickupKm
}

/** O sinal de cada corrida: cor + forma + palavra (DESIGN.md). */
enum class Sinal(val rotulo: String) { Compensou("Compensou"), Perto("Ficou perto"), NaoCompensou("Não compensou") }

enum class Periodo(val rotulo: String) { Hoje("Hoje"), Semana("Semana"), Mes("Mês") }

data class Resumo(
    val recebido: Double,
    val custo: Double,
    val sobra: Double,
    val kmTotal: Double,
    val minutos: Int,
    val quantidade: Int,
    /** Recebido ÷ km rodados (corrida + embarque). */
    val recebidoPorKm: Double?,
    /** Sobra ÷ horas das corridas com tempo informado. */
    val sobraPorHora: Double?,
)

object Extrato {
    /** "Ficou perto" vai até 15% abaixo da regra (o mesmo do overlay, ESCOPO M-D). */
    const val TOLERANCIA_PERTO = 0.15

    fun custo(c: Corrida, custoKm: Double): Double = c.kmTotal * custoKm
    fun sobra(c: Corrida, custoKm: Double): Double = c.amount - custo(c, custoKm)
    fun recebidoPorKm(c: Corrida): Double? = c.kmTotal.takeIf { it > 0 }?.let { c.amount / it }

    fun sinal(c: Corrida, minimoPorKm: Double): Sinal {
        val porKm = recebidoPorKm(c) ?: return Sinal.Compensou // sem km (ex.: entrega por hora): não julga pela distância
        return when {
            porKm >= minimoPorKm -> Sinal.Compensou
            porKm >= minimoPorKm * (1 - TOLERANCIA_PERTO) -> Sinal.Perto
            else -> Sinal.NaoCompensou
        }
    }

    fun resumo(lista: List<Corrida>, custoKm: Double): Resumo {
        val recebido = lista.sumOf { it.amount }
        val km = lista.sumOf { it.kmTotal }
        val custo = km * custoKm
        val comTempo = lista.filter { (it.minutes ?: 0) > 0 }
        val minutos = comTempo.sumOf { it.minutes ?: 0 }
        val sobraComTempo = comTempo.sumOf { sobra(it, custoKm) }
        return Resumo(
            recebido = recebido,
            custo = custo,
            sobra = recebido - custo,
            kmTotal = km,
            minutos = minutos,
            quantidade = lista.size,
            recebidoPorKm = km.takeIf { it > 0 }?.let { recebido / it },
            sobraPorHora = minutos.takeIf { it > 0 }?.let { sobraComTempo / (it / 60.0) },
        )
    }

    /** Início (inclusive) e fim (exclusivo) do período no fuso do celular. Semana começa na segunda. */
    fun intervalo(p: Periodo, agora: Instant, fuso: ZoneId): Pair<Instant, Instant> {
        val hoje = agora.atZone(fuso).toLocalDate()
        val (de, ate) = when (p) {
            Periodo.Hoje -> hoje to hoje.plusDays(1)
            Periodo.Semana -> hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it to it.plusWeeks(1) }
            Periodo.Mes -> hoje.withDayOfMonth(1).let { it to it.plusMonths(1) }
        }
        return de.atStartOfDay(fuso).toInstant() to ate.atStartOfDay(fuso).toInstant()
    }

    /** Agrupa por dia (mais recente primeiro), corridas mais recentes primeiro dentro do dia. */
    fun porDia(lista: List<Corrida>, fuso: ZoneId): List<Pair<LocalDate, List<Corrida>>> =
        lista.mapNotNull { c -> runCatching { Instant.parse(c.startedAt) }.getOrNull()?.let { it to c } }
            .sortedByDescending { it.first }
            .groupBy({ it.first.atZone(fuso).toLocalDate() }, { it.second })
            .toList()

    /** Minutos entre dois instantes, para quem quiser marcar início e fim. */
    fun minutosEntre(inicio: Instant, fim: Instant): Int = Duration.between(inicio, fim).toMinutes().toInt().coerceAtLeast(0)
}
