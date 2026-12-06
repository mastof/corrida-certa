package app.corridacerta

import app.corridacerta.ui.mapa.CandidatoPino
import app.corridacerta.ui.mapa.FormaPino
import app.corridacerta.ui.mapa.TamanhoPino
import app.corridacerta.ui.mapa.arrumarPinos
import org.junit.Assert.assertEquals
import org.junit.Test

class PinosTest {
    private val t = TamanhoPino(76f, 42f, 26f, 36f, 2f)

    @Test fun longeUmDoOutroTodosCompletos() {
        val r = arrumarPinos(listOf(CandidatoPino(1, 100f, 100f, 6290, false), CandidatoPino(2, 300f, 300f, null, false)), t)
        assertEquals(listOf(FormaPino.Completo, FormaPino.Completo), r.map { it.forma })
    }

    @Test fun sobrepostosOMaisBaratoGanhaEOutroViraBolinha() {
        val r = arrumarPinos(listOf(
            CandidatoPino(1, 100f, 100f, 6490, false),
            CandidatoPino(2, 110f, 105f, 6290, false),
            CandidatoPino(3, 105f, 95f, null, false),
        ), t)
        val forma = r.associate { it.candidato.id to it.forma }
        assertEquals(FormaPino.Completo, forma[2])
        assertEquals(FormaPino.Bolinha, forma[1])
        assertEquals(FormaPino.Bolinha, forma[3])
        // bolinhas embaixo, pino completo por último (por cima)
        assertEquals(2, r.last().candidato.id)
    }

    @Test fun oMaisBaratoNuncaEncolheEFicaPorCima() {
        val r = arrumarPinos(listOf(
            CandidatoPino(1, 100f, 100f, 6090, true),
            CandidatoPino(2, 400f, 100f, 6190, false),
            CandidatoPino(3, 104f, 100f, 5990, false),
        ), t)
        val forma = r.associate { it.candidato.id to it.forma }
        assertEquals(FormaPino.Completo, forma[1])
        assertEquals(FormaPino.Bolinha, forma[3])
        assertEquals(1, r.last().candidato.id)
    }
}
