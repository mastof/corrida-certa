package app.corridacerta

import app.corridacerta.dados.Abastecimento
import app.corridacerta.dados.Custo
import app.corridacerta.dados.ELETRICO
import app.corridacerta.dados.Energias
import app.corridacerta.dados.ItemManutencao
import app.corridacerta.dados.Origem
import app.corridacerta.dados.Sugestoes
import app.corridacerta.dados.Veiculo
import app.corridacerta.dados.alternarEnergia
import app.corridacerta.dados.combustiveis
import app.corridacerta.dados.energiaPorKm
import app.corridacerta.dados.soEletrico
import app.corridacerta.dados.tornarPrincipal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergiaTest {
    @Test
    fun `unidades de cada energia`() {
        assertEquals("km/l", Energias.de("GASOLINA").consumoUn)
        assertEquals("por m³", Energias.de("GNV").porUnidade)
        val e = Energias.de(ELETRICO)
        assertEquals("km/kWh", e.consumoUn)
        assertEquals("kWh", e.quantidadeUn)
        assertEquals("por kWh", e.porUnidade)
        assertFalse(e.temPosto)
    }

    @Test
    fun `marcar varias, desmarcar a principal passa os numeros para a proxima`() {
        var v = Veiculo(combustivel = "GASOLINA", consumoKmL = 11.0, precoCombustivel = 6.0)
        v = v.alternarEnergia("ETANOL").alternarEnergia(ELETRICO)
        assertEquals(listOf("GASOLINA", "ETANOL", ELETRICO), v.combustiveis)
        v = v.copy(consumosExtra = mapOf("ETANOL" to 7.7, ELETRICO to 6.5), precosExtra = mapOf("ETANOL" to 4.2))

        val semGasolina = v.alternarEnergia("GASOLINA")
        assertEquals("ETANOL", semGasolina.combustivel)
        assertEquals(7.7, semGasolina.consumoKmL!!, 1e-9)
        assertEquals(4.2, semGasolina.precoCombustivel!!, 1e-9)
        assertEquals(listOf(ELETRICO), semGasolina.outrosCombustiveis)
        assertEquals(mapOf(ELETRICO to 6.5), semGasolina.consumosExtra)

        // a última não sai
        val so = Veiculo(combustivel = ELETRICO)
        assertEquals(so, so.alternarEnergia(ELETRICO))
        assertTrue(so.soEletrico)
    }

    @Test
    fun `tornar principal troca sem perder numeros`() {
        val v = Veiculo(combustivel = "GASOLINA", consumoKmL = 11.0, precoCombustivel = 6.0,
            outrosCombustiveis = listOf(ELETRICO), consumosExtra = mapOf(ELETRICO to 6.5), precosExtra = mapOf(ELETRICO to 0.8))
        val t = v.tornarPrincipal(ELETRICO)
        assertEquals(ELETRICO, t.combustivel)
        assertEquals(6.5, t.consumoKmL!!, 1e-9)
        assertEquals(0.8, t.precoCombustivel!!, 1e-9)
        assertEquals(listOf("GASOLINA"), t.outrosCombustiveis)
        assertEquals(11.0, t.consumosExtra["GASOLINA"]!!, 1e-9)
        assertEquals(6.0, t.precosExtra["GASOLINA"]!!, 1e-9)
        assertEquals(v, t.tornarPrincipal("GASOLINA"))
    }

    @Test
    fun `carro eletrico - energia em kWh, tarifa media e sem oleo`() {
        val v = Veiculo(combustivel = ELETRICO, consumoKmL = 6.5, oleo = ItemManutencao(250.0, 10_000), pneus = ItemManutencao(1600.0, 40_000))
        val c = Custo.calcular(v, mediaDosPostos = 6.49) // média de posto não vale para elétrico
        assertEquals(Origem.Tarifa, c.preco!!.origem)
        assertEquals(Energias.TARIFA_KWH_PADRAO, c.preco.valor, 1e-9)
        val energia = c.variaveis.first()
        assertEquals("Energia", energia.nome)
        assertEquals("R$ 0,95 ÷ 6,5 km/kWh", energia.conta)
        assertTrue(c.variaveis.none { it.nome == "Óleo" })
        assertEquals(0.95 / 6.5 + 0.04, c.variavel!!, 1e-9)
    }

    @Test
    fun `consumo pelos abastecimentos so da energia principal`() {
        val ab = listOf(
            Abastecimento("2026-12-01T10:00:00Z", 1000, 40.0, 6.0, energia = "GASOLINA"),
            Abastecimento("2026-12-03T10:00:00Z", 1440, 40.0, 6.0, energia = "GASOLINA"),
            Abastecimento("2026-12-04T10:00:00Z", 1500, 30.0, 0.9, energia = ELETRICO),
        )
        val v = Veiculo(combustivel = "GASOLINA", abastecimentos = ab)
        assertEquals(11.0, Custo.consumo(v)!!.valor, 1e-9)
        assertEquals(6.0, Custo.preco(v, null)!!.valor, 1e-9)
    }

    @Test
    fun `sugestoes do eletrico e das extras`() {
        val v = Sugestoes.aplicar(Veiculo(combustivel = ELETRICO))
        assertEquals(6.5, v.consumoKmL!!, 1e-9)
        assertNull(v.oleo.custo)
        assertEquals(20_000, v.revisao.intervaloKm)
        val flex = Sugestoes.aplicar(Veiculo(combustivel = "GASOLINA", outrosCombustiveis = listOf("ETANOL")))
        assertEquals(8.0, flex.consumosExtra["ETANOL"]!!, 1e-9)
        assertEquals(250.0, flex.oleo.custo!!, 1e-9)
        assertNull(Custo.energiaPorKm(flex, "ETANOL")) // sem preço do etanol ainda
        val hibrido = Veiculo(outrosCombustiveis = listOf(ELETRICO), consumosExtra = mapOf(ELETRICO to 6.5))
        assertEquals(0.95 / 6.5, Custo.energiaPorKm(hibrido, ELETRICO)!!, 1e-9)
    }
}
