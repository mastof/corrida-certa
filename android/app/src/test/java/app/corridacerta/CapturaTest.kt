package app.corridacerta

import app.corridacerta.dados.Captura
import app.corridacerta.dados.LeitorOfertas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapturaTest {
    @Test
    fun `nomes, ruas e bairros somem, numeros e palavras da oferta ficam`() {
        assertEquals("••• •••, 1200", Captura.anonimizar("Rua Augusta, 1200"))
        assertEquals("••• •••, 1578 · •••", Captura.anonimizar("Av. Paulista, 1578 · Jardins"))
        assertEquals("4 min (1,2 km) de distância", Captura.anonimizar("4 min (1,2 km) de distância"))
        assertEquals("Viagem de 15 min (6,3 km)", Captura.anonimizar("Viagem de 15 min (6,3 km)"))
        assertEquals("Est. de R$1,96/km", Captura.anonimizar("Est. de R$1,96/km"))
        assertEquals("UberX · 4,9 ★ · •••", Captura.anonimizar("UberX · 4,9 ★ · Mariana"))
        assertEquals("800 m até o passageiro", Captura.anonimizar("800 m até o passageiro"))
    }

    @Test
    fun `so guarda telas com numeros de corrida`() {
        assertTrue(Captura.interessa(listOf("Nova viagem", "R$ 18,40")))
        assertTrue(Captura.interessa(listOf("8,4 km")))
        assertFalse(Captura.interessa(listOf("Você está online", "Procurando viagens")))
    }

    @Test
    fun `tela capturada leva o que o leitor entendeu e exporta uma por linha`() {
        val textos = listOf("UberX", "R$ 18,40", "4 min (1,2 km) de distância", "Rua Augusta, 1200", "Viagem de 15 min (6,3 km)", "Aceitar")
        val t = Captura.montar("2026-12-06T12:00:00Z", "com.ubercab.driver", textos, LeitorOfertas.ler("Uber", textos))
        assertEquals("••• •••, 1200", t.textos[3])
        assertEquals("valor 18.4 · embarque 1.2 km/4 min · viagem 6.3 km/15 min", t.lido)
        assertNull(Captura.montar("2026-12-06T12:00:00Z", "x", listOf("R$ 5"), null).lido)
        val arquivo = Captura.exportar(listOf(t, t)).trimEnd().lines()
        assertEquals(3, arquivo.size)
        assertTrue(arquivo[0].startsWith("# Corrida Certa"))
        assertTrue(arquivo[1].contains("\"pacote\":\"com.ubercab.driver\""))
        assertFalse(arquivo.joinToString().contains("Augusta"))
    }

    @Test
    fun `telefone, cep e numero de pedido somem, valores e numeros curtos ficam`() {
        assertEquals("••• (•••", Captura.anonimizar("Ligar (11) 98765-4321"))
        assertEquals("••• •••", Captura.anonimizar("CEP 01310-100"))
        assertEquals("Pedido #•••", Captura.anonimizar("Pedido #4812345"))
        assertEquals("R$ 1.234,56", Captura.anonimizar("R$ 1.234,56"))
        assertEquals("R$ 12.345,67", Captura.anonimizar("R$ 12.345,67"))
        assertEquals("1 h 5 min · 22:15", Captura.anonimizar("1 h 5 min · 22:15"))
    }
}
