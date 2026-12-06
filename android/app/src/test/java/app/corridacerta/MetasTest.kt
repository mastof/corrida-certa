package app.corridacerta

import app.corridacerta.dados.Metas
import app.corridacerta.dados.Periodo
import app.corridacerta.dados.Veiculo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetasTest {
    @Test
    fun `meta diaria calcula semana e mes pelos dias que roda`() {
        val m = Metas.de(Veiculo(metaDia = 150.0, diasPorSemana = 6))
        assertEquals(150.0, m.dia!!, 1e-9)
        assertEquals(900.0, m.semana!!, 1e-9)
        assertEquals(900.0 * 30 / 7, m.mes!!, 1e-9) // ≈ 3.857
        assertEquals(m.semana, m.de(Periodo.Semana))
    }

    @Test
    fun `valor diferente usa o que a pessoa escreveu`() {
        val m = Metas.de(Veiculo(metaDia = 150.0, metasSeparadas = true, metaSemanaPropria = 1000.0, metaMesPropria = null))
        assertEquals(150.0, m.dia!!, 1e-9)
        assertEquals(1000.0, m.semana!!, 1e-9)
        assertNull(m.mes)
    }

    @Test
    fun `meta antiga de um valor so vira diaria`() {
        assertEquals(100.0, Metas.diaria(Veiculo(metaLucro = 600.0, metaPeriodo = Periodo.Semana, diasPorSemana = 6))!!, 1e-9)
        assertEquals(50.0, Metas.diaria(Veiculo(metaLucro = 50.0, metaPeriodo = Periodo.Hoje))!!, 1e-9)
        assertEquals(3000.0 / (5 * 30.0 / 7), Metas.diaria(Veiculo(metaLucro = 3000.0, metaPeriodo = Periodo.Mes, diasPorSemana = 5))!!, 1e-9)
        assertNull(Metas.de(Veiculo()).dia)
    }
}
