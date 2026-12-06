package app.corridacerta

import app.corridacerta.util.nomeDoNivel
import app.corridacerta.util.pesoVoto
import app.corridacerta.util.precoBomba
import app.corridacerta.util.reais
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatoTest {
    @Test
    fun `preço sempre com 3 casas como na bomba`() {
        assertEquals("6,099", precoBomba(6099))
        assertEquals("4,290", precoBomba(4290))
        assertEquals("0,500", precoBomba(500))
    }

    @Test
    fun `dinheiro em reais com 2 casas`() {
        assertEquals("R$\u00A011,14", reais(11.14))
        assertEquals("R$\u00A01.250,00", reais(1250.0))
    }

    @Test
    fun `peso do voto e nome do nível`() {
        assertEquals("1,5×", pesoVoto(1.5))
        assertEquals("2×", pesoVoto(2.0))
        assertEquals("Confiável", nomeDoNivel("confiavel"))
        assertEquals("Novato", nomeDoNivel("novato"))
    }
}

class MaquininhaTest {
    private val m = app.corridacerta.util.Maquininha

    @org.junit.Test
    fun `digitos entram pela direita como na maquininha`() {
        var d = ""
        var t = ""
        for (tecla in listOf('1', '2', '5')) { val novo = t + tecla; d = m.mudar(d, t, novo); t = m.formatar(d, 2) }
        org.junit.Assert.assertEquals("1,25", t)
        org.junit.Assert.assertEquals(1.25, m.valor(d, 2)!!, 1e-9)
        // mais dígitos: milhar com ponto
        for (tecla in listOf('0', '0')) { val novo = t + tecla; d = m.mudar(d, t, novo); t = m.formatar(d, 2) }
        org.junit.Assert.assertEquals("125,00", t)
        d = m.mudar(d, t, t + "0"); t = m.formatar(d, 2)
        org.junit.Assert.assertEquals("1.250,00", t)
    }

    @org.junit.Test
    fun `apagar tira o ultimo digito, ate com a virgula`() {
        org.junit.Assert.assertEquals("12", m.mudar("125", "1,25", "1,2"))
        org.junit.Assert.assertEquals("12", m.mudar("125", "1,25", "125")) // apagou a vírgula
        org.junit.Assert.assertEquals("", m.mudar("1", "0,01", "0,0"))
        org.junit.Assert.assertEquals("", m.formatar("", 2))
    }

    @org.junit.Test
    fun `valor ja salvo volta como digitos`() {
        org.junit.Assert.assertEquals("2490", m.digitosDe(24.9, 2))
        org.junit.Assert.assertEquals("24,90", m.formatar(m.digitosDe(24.9, 2), 2))
        org.junit.Assert.assertEquals("", m.digitosDe(null, 2))
        org.junit.Assert.assertEquals("6,890", m.formatar(m.digitosDe(6.89, 3), 3))
    }
}
