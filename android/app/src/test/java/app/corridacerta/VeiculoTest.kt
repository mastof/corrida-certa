package app.corridacerta

import app.corridacerta.dados.Abastecimento
import app.corridacerta.dados.Custo
import app.corridacerta.dados.ItemManutencao
import app.corridacerta.dados.Origem
import app.corridacerta.dados.Posse
import app.corridacerta.dados.Veiculo
import app.corridacerta.ui.telas.veiculo.formatarCampo
import app.corridacerta.ui.telas.veiculo.lerNumero
import app.corridacerta.ui.telas.veiculo.reaisKm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VeiculoTest {
    private fun ab(dia: Int, km: Int, litros: Double, preco: Double = 6.0, cheio: Boolean = true) =
        Abastecimento("2026-11-%02dT10:00:00Z".format(dia), km, litros, preco, cheio)

    @Test
    fun `consumo de tanque cheio a tanque cheio`() {
        // 1º cheio no km 10.000; depois 20 L (parcial) e 20 L (cheio) até o km 10.480 → 480 km ÷ 40 L = 12 km/l
        val lista = listOf(ab(1, 10_000, 35.0), ab(5, 10_250, 20.0, cheio = false), ab(9, 10_480, 20.0))
        assertEquals(12.0, Custo.consumoPelosAbastecimentos(lista)!!, 1e-9)
        // um tanque cheio só não dá consumo
        assertNull(Custo.consumoPelosAbastecimentos(listOf(ab(1, 10_000, 35.0), ab(5, 10_250, 20.0, cheio = false))))
    }

    @Test
    fun `km por mes estimado so com uma semana de dados`() {
        assertNull(Custo.kmMesPelosAbastecimentos(listOf(ab(1, 10_000, 30.0), ab(3, 10_300, 30.0))))
        // 1.000 km em 10 dias → 3.000 km por mês
        assertEquals(3000, Custo.kmMesPelosAbastecimentos(listOf(ab(1, 10_000, 30.0), ab(11, 11_000, 30.0))))
    }

    @Test
    fun `custo variavel e total, com a conta`() {
        val v = Veiculo(
            consumoKmL = 10.0,
            oleo = ItemManutencao(custo = 200.0, intervaloKm = 5000),
            pneus = ItemManutencao(custo = 1600.0, intervaloKm = 40_000),
            seguroAno = 2400.0,
            celularMes = 50.0,
            kmPorMes = 4000,
        )
        val r = Custo.calcular(v, mediaDosPostos = 6.0)
        // combustível 6,00 ÷ 10 = 0,60; óleo 0,04; pneus 0,04 → 0,68 rodando
        assertEquals(0.68, r.variavel!!, 1e-9)
        assertEquals(Origem.Postos, r.preco!!.origem)
        // fixos: seguro 200 + celular 50 = 250 por mês ÷ 4.000 km = 0,0625
        assertEquals(250.0, r.fixosMesTotal, 1e-9)
        assertEquals(0.7425, r.total!!, 1e-9)
        assertEquals("R$ 6,000 ÷ 10,0 km/l", r.variaveis.first().conta)
        assertTrue(r.faltando.isEmpty())
    }

    @Test
    fun `preco informado vence o abastecimento, que vence os postos`() {
        val base = Veiculo(consumoKmL = 10.0, abastecimentos = listOf(ab(1, 1000, 30.0, preco = 5.5)))
        assertEquals(5.5, Custo.calcular(base, 6.0).preco!!.valor, 1e-9)
        assertEquals(5.0, Custo.calcular(base.copy(precoCombustivel = 5.0), 6.0).preco!!.valor, 1e-9)
    }

    @Test
    fun `sem consumo nao ha custo, e diz o que falta`() {
        val r = Custo.calcular(Veiculo(seguroAno = 1200.0), mediaDosPostos = null)
        assertNull(r.variavel)
        assertNull(r.total)
        assertEquals(listOf("consumo (km por litro)", "preço da gasolina", "km rodados por mês"), r.faltando)
    }

    @Test
    fun `alugado nao deprecia, proprio nao paga aluguel`() {
        val alugado = Custo.calcular(Veiculo(posse = Posse.Alugado, aluguelOuParcelaMes = 2000.0, valorVeiculo = 60_000.0, consumoKmL = 10.0), 6.0)
        assertEquals(listOf("Aluguel"), alugado.fixosMes.map { it.nome })
        val proprio = Custo.calcular(Veiculo(posse = Posse.Proprio, aluguelOuParcelaMes = 2000.0, valorVeiculo = 60_000.0, consumoKmL = 10.0), 6.0)
        assertEquals(listOf("Depreciação"), proprio.fixosMes.map { it.nome })
        assertEquals(500.0, proprio.fixosMesTotal, 1e-9) // 10% de 60 mil ÷ 12
    }

    @Test
    fun `lembretes pela quilometragem`() {
        val v = Veiculo(
            hodometroKm = 52_300,
            oleo = ItemManutencao(custo = 200.0, intervaloKm = 5000, ultimoKm = 47_500), // vence no 52.500
            revisao = ItemManutencao(custo = 600.0, intervaloKm = 10_000, ultimoKm = 42_000), // venceu no 52.000
        )
        val l = Custo.lembretes(v)
        assertEquals("Revisão", l[0].nome)
        assertEquals(-300, l[0].faltamKm)
        assertEquals(200, l[1].faltamKm)
    }

    @Test
    fun `compensa desviar`() {
        // aqui 6,09, perto 6,49, 40 L → economia 16,00; desvio 3 km × 0,60 = 1,80 → sobra 14,20
        val r = Custo.desvio(6.09, 6.49, 40.0, 3.0, 0.60)
        assertEquals(16.0, r.economia, 1e-9)
        assertEquals(1.8, r.custoDoDesvio, 1e-9)
        assertTrue(r.compensa)
        // diferença pequena e desvio longo: não compensa
        assertFalse(Custo.desvio(6.45, 6.49, 40.0, 8.0, 0.60).compensa)
    }

    @Test
    fun `mediana dos postos`() {
        assertEquals(6.1, Custo.mediana(listOf(6.5, 5.9, 6.1))!!, 1e-9)
        assertEquals(6.0, Custo.mediana(listOf(5.9, 6.1))!!, 1e-9)
        assertNull(Custo.mediana(emptyList()))
    }

    @Test
    fun `campo de numero com virgula`() {
        assertEquals(6.5, lerNumero("6,5")!!, 1e-9)
        assertEquals(6.0, lerNumero("6,")!!, 1e-9)
        assertNull(lerNumero(""))
        assertNull(lerNumero(","))
        assertEquals("11,5", formatarCampo(11.5, 1))
        assertEquals("5000", formatarCampo(5000.0, 0))
        assertEquals("R$ 0,043", reaisKm(0.0425))
        assertEquals("R$\u00A00,68", reaisKm(0.68))
    }

    @Test
    fun `sugestoes so preenchem o que esta vazio`() {
        val moto = app.corridacerta.dados.Sugestoes.aplicar(Veiculo(tipo = app.corridacerta.dados.TipoVeiculo.Moto, oleo = ItemManutencao(custo = 80.0)))
        assertEquals(38.0, moto.consumoKmL!!, 1e-9)
        assertEquals(80.0, moto.oleo.custo!!, 1e-9) // o que a pessoa pôs fica
        assertEquals(3000, moto.oleo.intervaloKm)
        assertEquals(3000, moto.kmPorMes)
        assertEquals(12.0, moto.depreciacaoAnoPct, 1e-9)
        val carro = app.corridacerta.dados.Sugestoes.aplicar(Veiculo(combustivel = "ETANOL", consumoKmL = 9.5))
        assertEquals(9.5, carro.consumoKmL!!, 1e-9)
        // com as sugestões, o custo por km já existe (preço dos postos)
        assertTrue(Custo.calcular(carro, 4.5).variavel!! > 0)
    }

    @Test
    fun `hodometro projetado pelos km do mes`() {
        val leitura = java.time.Instant.parse("2026-11-05T12:00:00Z")
        val v = Veiculo(hodometroKm = 50_000, hodometroEm = leitura.toString(), kmPorMes = 3000)
        // 10 dias depois: + 1.000 km
        assertEquals(51_000, Custo.hodometroProjetado(v, leitura.plus(java.time.Duration.ofDays(10))))
        // sem km por mês, fica a leitura
        assertEquals(50_000, Custo.hodometroProjetado(v.copy(kmPorMes = null), leitura.plus(java.time.Duration.ofDays(10))))
    }

    @Test
    fun `depreciacao escolhida na moto fica ao trocar a energia`() {
        val moto = Veiculo(tipo = app.corridacerta.dados.TipoVeiculo.Moto, cadastrado = true, depreciacaoAnoPct = 10.0)
        assertEquals(10.0, app.corridacerta.dados.Sugestoes.aplicar(moto).depreciacaoAnoPct, 1e-9)
    }
}
