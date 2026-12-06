package app.corridacerta

import app.corridacerta.dados.Autor
import app.corridacerta.dados.ErroApi
import app.corridacerta.ui.telas.combustivel.Conferir
import app.corridacerta.ui.telas.combustivel.Rota
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import app.corridacerta.ui.telas.combustivel.pilhaDoTexto
import app.corridacerta.ui.telas.combustivel.pilhaEmTexto
import app.corridacerta.util.Combustivel
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CombustivelNavegacaoTest {
    @Test
    fun pilhaSobreviveAoEstadoSalvo() {
        val conferir = Conferir(7, 12, "Posto Ipiranga", "etanol", 4.199, "2026-12-06T10:00:00Z", 1.0, 3.0, Autor("u1", "Ana", "colaborador"))
        val pilha = listOf(
            Rota.Mapa,
            Rota.Posto(12),
            Rota.Confere(conferir),
            Rota.Informar(12, Combustivel.Etanol),
            Rota.Avaliar(12, "Posto Ipiranga"),
            Rota.Comentarios(12, "Posto Ipiranga"),
        )
        assertEquals(pilha, pilhaDoTexto(pilhaEmTexto(pilha)))
    }

    @Test
    fun pilhaEstragadaVoltaParaOMapa() {
        assertEquals(listOf(Rota.Mapa), pilhaDoTexto("isso não é json"))
        assertEquals(listOf(Rota.Mapa), pilhaDoTexto("[]"))
    }

    @Test
    fun mensagemNuncaTemTextoCruDeExcecao() {
        // texto do app (código snake_case): aparece
        assertEquals("Você já votou neste preço", mensagemDeErro(ErroApi(409, "already_voted", "Você já votou neste preço")))
        // texto técnico do framework, sem código ou fora do padrão: frase pronta
        assertEquals("Não deu certo agora. Tente de novo.", mensagemDeErro(ErroApi(400, "bad_request", "Body cannot be empty when content-type is set")))
        assertEquals("Não deu certo agora. Tente de novo.", mensagemDeErro(ErroApi(404, "foto: HTTP 404")))
        assertEquals("Não deu certo agora. Tente de novo.", mensagemDeErro(ErroApi(400, "Bad Request", "body/price must be number")))
        assertEquals("Muitas tentativas seguidas. Espere um minuto e tente de novo.", mensagemDeErro(ErroApi(429, "Too Many Requests", "Rate limit exceeded")))
    }

    @Test
    fun cancelamentoNaoViraMensagem() {
        assertThrows(CancellationException::class.java) { mensagemDeErro(CancellationException("saiu da tela")) }
    }
}
