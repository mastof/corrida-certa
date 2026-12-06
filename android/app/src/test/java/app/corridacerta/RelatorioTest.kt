package app.corridacerta

import app.corridacerta.dados.Corrida
import app.corridacerta.dados.Periodo
import app.corridacerta.dados.Relatorio
import app.corridacerta.dados.Turno
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class RelatorioTest {
    private val sp = ZoneId.of("America/Sao_Paulo")
    private val dez = YearMonth.of(2026, 12)
    private val corridas = listOf(
        Corrida("0", "2026-12-01T02:30:00Z", "Uber", 99.0, 10.0), // 30/11 em SP: fica de fora
        Corrida("1", "2026-12-01T12:00:00Z", "Uber", 30.0, 10.0, 0.0, 20),
        Corrida("2", "2026-12-01T13:00:00Z", "99", 20.0, 8.0, 2.0, 15),
        Corrida("3", "2026-12-05T15:00:00Z", "Uber", 25.0, 5.0, 0.0, 10),
    )
    private val agora = Instant.parse("2026-12-06T12:00:00Z")

    @Test
    fun `soma o mes no fuso do celular, por dia e por plataforma`() {
        val r = Relatorio.montar(corridas, 0.5, emptyList(), dez, sp, null, Periodo.Semana, agora)
        assertEquals("Ganhos de dezembro de 2026", r.titulo)
        assertEquals(3, r.resumo.quantidade)
        assertEquals(75.0, r.resumo.recebido, 1e-9)
        assertEquals(75.0 - 25.0 * 0.5, r.resumo.sobra, 1e-9)
        assertEquals(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5)), r.dias.map { it.dia })
        assertEquals(2, r.dias[0].corridas)
        assertEquals(50.0 - 20.0 * 0.5, r.dias[0].sobra, 1e-9)
        assertEquals(listOf("Uber", "99"), r.plataformas.map { it.plataforma })
        assertEquals(listOf("1", "2", "3"), r.corridas.map { it.id })
        assertNull(r.meta) // meta semanal não entra no relatório do mês
    }

    @Test
    fun `meta mensal e horas online entram`() {
        val turnos = listOf(Turno("2026-12-01T11:00:00Z", "2026-12-01T15:00:00Z"))
        val r = Relatorio.montar(corridas, 0.5, turnos, dez, sp, 100.0, Periodo.Mes, agora)
        assertEquals(240, r.minutosOnline)
        assertEquals(62.5 / 4, r.sobraPorHoraOnline!!, 1e-9)
        assertEquals(37.5, r.meta!!.falta, 1e-9)
        assertEquals("corrida-certa-2026-12.pdf", Relatorio.nomeDoArquivo(dez, "pdf"))
    }
}
