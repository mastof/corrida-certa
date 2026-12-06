package app.corridacerta

import app.corridacerta.dados.Corrida
import app.corridacerta.dados.Ganhos
import app.corridacerta.dados.GuardaTurnosNaMemoria
import app.corridacerta.dados.Turno
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class GanhosTest {
    private val sp = ZoneId.of("America/Sao_Paulo")
    private val corridas = listOf(
        Corrida("1", "2026-12-05T12:10:00Z", "Uber", 24.90, 8.4, 1.2, 22),
        Corrida("2", "2026-12-05T13:00:00Z", "99", 12.00, 5.0, 1.0, 15),
        Corrida("3", "2026-12-05T14:00:00Z", "Uber", 30.00, 10.0, 0.0, 25),
        Corrida("4", "2026-12-05T15:00:00Z", "Particular; Ana", 25.00, 4.2, 0.0, 9),
    )

    @Test
    fun `por plataforma soma e ordena pelo recebido`() {
        val p = Ganhos.porPlataforma(corridas, 0.5)
        assertEquals(listOf("Uber", "Particular; Ana", "99"), p.map { it.plataforma })
        assertEquals(2, p[0].quantidade)
        assertEquals(54.90, p[0].recebido, 1e-9)
        assertEquals(54.90 - 19.6 * 0.5, p[0].sobra, 1e-9)
    }

    @Test
    fun `meta mostra quanto falta e quando bateu`() {
        val m = Ganhos.meta(300.0, 120.0)!!
        assertEquals(180.0, m.falta, 1e-9)
        assertEquals(0.4, m.fracao, 1e-9)
        assertFalse(m.batida)
        val b = Ganhos.meta(100.0, 130.0)!!
        assertEquals(0.0, b.falta, 1e-9)
        assertEquals(1.0, b.fracao, 1e-9)
        assertTrue(b.batida)
        assertNull(Ganhos.meta(null, 10.0))
        assertNull(Ganhos.meta(0.0, 10.0))
    }

    @Test
    fun `minutos online cortam no periodo e turno aberto conta ate agora`() {
        val de = Instant.parse("2026-12-05T03:00:00Z") // meia-noite em SP
        val ate = Instant.parse("2026-12-06T03:00:00Z")
        val turnos = listOf(
            Turno("2026-12-05T01:00:00Z", "2026-12-05T04:00:00Z"), // 1 h dentro do dia
            Turno("2026-12-05T12:00:00Z", "2026-12-05T16:30:00Z"), // 4 h 30
            Turno("2026-12-05T20:00:00Z"), // aberto
        )
        assertEquals(60 + 270 + 45, Ganhos.minutosOnline(turnos, de, ate, Instant.parse("2026-12-05T20:45:00Z")))
        assertEquals(50.0, Ganhos.sobraPorHoraOnline(100.0, 120)!!, 1e-9)
        assertNull(Ganhos.sobraPorHoraOnline(100.0, 0))
    }

    @Test
    fun `iniciar nao abre dois turnos e encerrar fecha o aberto`() {
        val g = GuardaTurnosNaMemoria()
        val t0 = Instant.parse("2026-12-05T12:00:00Z")
        g.iniciar(t0)
        g.iniciar(t0.plusSeconds(60))
        assertEquals(1, g.ler().size)
        g.encerrar(t0.plusSeconds(3600))
        assertNull(g.aberto())
        assertEquals("2026-12-05T13:00:00Z", g.ler().single().fim)
    }

    @Test
    fun `csv com ponto e virgula, virgula decimal e total`() {
        val linhas = Ganhos.csv(corridas, 0.5, sp).trimEnd().split("\r\n")
        assertEquals(6, linhas.size)
        assertEquals("data;hora;plataforma;recebido;km da corrida;km até o embarque;minutos;custo do veículo;sobrou;origem", linhas[0])
        assertEquals("05/12/2026;09:10;Uber;24,90;8,4;1,2;22;4,80;20,10;manual", linhas[1])
        assertEquals("05/12/2026;12:00;\"Particular; Ana\";25,00;4,2;0,0;9;2,10;22,90;manual", linhas[4])
        assertTrue(linhas[5].startsWith("total;;4 corridas;91,90;"))
    }
}
