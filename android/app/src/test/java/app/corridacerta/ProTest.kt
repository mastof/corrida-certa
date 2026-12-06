package app.corridacerta

import app.corridacerta.dados.Planos
import app.corridacerta.dados.Pro
import app.corridacerta.dados.RecursoPro
import app.corridacerta.dados.SituacaoPro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ProTest {
    private val agora = Instant.parse("2026-12-06T12:00:00Z")

    @Test
    fun `pro vale ate a data de fim que o servidor mandou`() {
        assertTrue(Pro.ativoEm(SituacaoPro(active = true, until = "2026-12-13T12:00:00Z"), agora))
        assertFalse(Pro.ativoEm(SituacaoPro(active = true, until = "2026-12-05T12:00:00Z"), agora))
        assertFalse(Pro.ativoEm(SituacaoPro(active = false), agora))
    }

    @Test
    fun `precos e taxa da play`() {
        assertEquals(0.15, Planos.TAXA_PLAY, 1e-9)
        assertEquals(33, Planos.descontoAnual)
        assertEquals(7, Planos.DIAS_TESTE)
        // o líquido do mensal, depois dos 15% da Play
        assertEquals(8.42, Math.round(Planos.MENSAL * (1 - Planos.TAXA_PLAY) * 100) / 100.0, 1e-9)
    }

    @Test
    fun `todo recurso pro tem nome e porque`() {
        assertEquals(6, RecursoPro.entries.size)
        RecursoPro.entries.forEach { assertTrue(it.nome.isNotBlank() && it.porque.endsWith(".")) }
    }
}
