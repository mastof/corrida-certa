package app.corridacerta

import app.corridacerta.dados.GuardaDetectadasNaMemoria
import app.corridacerta.dados.LeitorCorridas
import app.corridacerta.tela.RecenteTela
import app.corridacerta.tela.Recentes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LeitorTest {
    private val agora = Instant.parse("2026-12-05T20:00:00Z")
    private fun ler(titulo: String?, texto: String?, quando: Instant = agora, id: String = "n1") =
        LeitorCorridas.ler("com.ubercab.driver", "Uber", titulo, texto, quando, id)

    @Test
    fun `corrida concluida com valor, km e minutos`() {
        val d = ler("Viagem concluída", "Você ganhou R$ 24,90 · 8,4 km · 22 min")!!
        assertEquals(24.90, d.valor, 1e-9)
        assertEquals(8.4, d.km!!, 1e-9)
        assertEquals(22, d.minutos)
        assertEquals("Uber", d.plataforma)
        assertEquals("notificacao", d.comoCorrida().origin)
    }

    @Test
    fun `sem km fica nulo e milhar com ponto`() {
        val d = ler("Entrega finalizada", "Você recebeu R$ 1.024,50")!!
        assertEquals(1024.50, d.valor, 1e-9)
        assertNull(d.km)
        assertEquals(0.0, d.comoCorrida().distanceKm, 1e-9)
    }

    @Test
    fun `oferta, promocao e aviso sem valor nao viram corrida`() {
        assertNull(ler("Nova viagem", "R$ 18,40 · 6 km · toque para aceitar"))
        assertNull(ler("Ganhe R$ 50 de bônus", "Complete 20 viagens"))
        assertNull(ler("Viagem concluída", "Avalie o passageiro"))
        assertNull(ler("Você está online", "Procurando viagens"))
        assertNull(ler(null, null))
    }

    @Test
    fun `mesmo aviso repetido em 15 minutos nao duplica`() {
        val fila = GuardaDetectadasNaMemoria()
        assertTrue(fila.adicionar(ler("Viagem concluída", "Você ganhou R$ 24,90", agora, "a")!!))
        assertFalse(fila.adicionar(ler("Viagem concluída", "Você ganhou R$ 24,90", agora.plusSeconds(60), "b")!!))
        assertTrue(fila.adicionar(ler("Viagem concluída", "Você ganhou R$ 24,90", agora.plusSeconds(20 * 60), "c")!!))
        assertEquals(2, fila.ler().size)
        fila.remover("a")
        assertEquals(listOf("c"), fila.ler().map { it.id })
    }

    @Test
    fun `com a chave do aviso, entregas de valor fixo nao viram uma so`() {
        val fila = GuardaDetectadasNaMemoria()
        fun aviso(id: String, chave: String, quando: Instant) =
            LeitorCorridas.ler("br.com.ifood.driver.app", "iFood", "Entrega finalizada", "Você ganhou R$ 7,00", quando, id, chave)!!
        assertTrue(fila.adicionar(aviso("a", "0|ifood|1|null|10", agora)))
        assertFalse(fila.adicionar(aviso("b", "0|ifood|1|null|10", agora))) // o mesmo aviso entregue de novo
        assertFalse(fila.adicionar(aviso("c", "0|ifood|1|null|10", agora.plusSeconds(30)))) // atualizado
        assertTrue(fila.adicionar(aviso("d", "0|ifood|2|null|10", agora.plusSeconds(5 * 60)))) // outra entrega, mesmo valor
        assertTrue(fila.adicionar(aviso("e", "0|ifood|1|null|10", agora.plusSeconds(12 * 60)))) // mesmo id de aviso, outra entrega
        assertEquals(listOf("a", "d", "e"), fila.ler().map { it.id })
    }

    @Test
    fun `importar varias de uma vez nao repete id`() {
        val fila = GuardaDetectadasNaMemoria()
        val d = ler("Viagem concluída", "Você ganhou R$ 24,90", agora, "a")!!
        fila.adicionarTodas(listOf(d, d.copy(id = "b")))
        fila.adicionarTodas(listOf(d.copy(id = "b"), d.copy(id = "c")))
        assertEquals(listOf("a", "b", "c"), fila.ler().map { it.id })
    }

    @Test
    fun `corrida da tela barra um aviso so, por 1h30 e 10 por cento`() {
        val t0 = 1_000_000L
        val lista = listOf(RecenteTela("com.ubercab.driver", 20.0, t0))
        // valor 15% diferente ou outro app: não é a mesma
        assertFalse(Recentes.casar(lista, "com.ubercab.driver", 23.0, "k1", t0 + 60_000).first)
        assertFalse(Recentes.casar(lista, "com.app99.driver", 20.0, "k1", t0 + 60_000).first)
        // depois de 1 h 30 já não barra
        assertFalse(Recentes.casar(lista, "com.ubercab.driver", 20.0, "k1", t0 + Recentes.JANELA_MS).first)
        val (casou, depois) = Recentes.casar(lista, "com.ubercab.driver", 21.0, "k1", t0 + 60_000)
        assertTrue(casou)
        // o mesmo aviso atualizado continua barrado; outro aviso de mesmo valor entra
        assertTrue(Recentes.casar(depois, "com.ubercab.driver", 21.0, "k1", t0 + 120_000).first)
        assertFalse(Recentes.casar(depois, "com.ubercab.driver", 20.0, "k2", t0 + 120_000).first)
        // sem chave: consome e sai da lista
        val (_, semChave) = Recentes.casar(lista, "com.ubercab.driver", 20.0, null, t0 + 60_000)
        assertTrue(semChave.isEmpty())
    }
}
