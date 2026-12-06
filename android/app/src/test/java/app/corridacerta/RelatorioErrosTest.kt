package app.corridacerta

import app.corridacerta.dados.ErroApi
import app.corridacerta.erros.Relatorios
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class RelatorioErrosTest {
    private fun lancarEm(ponto: () -> Unit): Throwable = runCatching { ponto() }.exceptionOrNull()!!

    @Test
    fun `erro de rede e recusa do servidor nao viram relatorio`() {
        assertFalse(Relatorios.valeRelatar(IOException("sem internet")))
        assertFalse(Relatorios.valeRelatar(SocketTimeoutException()))
        assertFalse(Relatorios.valeRelatar(ErroApi(422, "weak_password", "Senha curta")))
        assertTrue(Relatorios.valeRelatar(ErroApi(500, "internal_error", null)))
        assertTrue(Relatorios.valeRelatar(IllegalStateException("bug")))
        assertTrue(Relatorios.valeRelatar(NullPointerException()))
    }

    @Test
    fun `mesmo erro no mesmo ponto tem a mesma chave`() {
        fun a() { error("x") }
        fun b() { error("y") }
        val primeira = lancarEm { a() }
        val segunda = lancarEm { a() }
        val outra = lancarEm { b() }
        assertEquals(Relatorios.chave(primeira), Relatorios.chave(segunda))
        assertNotEquals(Relatorios.chave(primeira), Relatorios.chave(outra))
    }

    @Test
    fun `mensagem e pilha vao sem e-mail, token nem o JSON lido`() {
        val token = "3f2a9c1e-5b7d-4e8f-9a0b-1c2d3e4f5a6b.v2.Q2hhdmVEZUFzc2luYXR1cmFMb25nYTEyMzQ1Njc4OQ"
        val m = Relatorios.mensagem(IllegalStateException("falhou para ana.silva@exemplo.com com $token\nJSON input: {\"email\":\"ana@x.com\"}"))!!
        assertFalse(m.contains("ana.silva"))
        assertFalse(m.contains("Q2hhdmVE"))
        assertFalse(m.contains("3f2a9c1e"))
        assertFalse(m.contains("JSON input"))
        assertTrue(m.startsWith("falhou para •••@••• com"))
        assertEquals("Bearer •••", Relatorios.limpar("Bearer abc.def"))
        // erro de JSON não leva mensagem (repete a resposta do servidor)
        val json = runCatching { kotlinx.serialization.json.Json.decodeFromString<Map<String, Int>>("""{"email":"ana@x.com"}""") }.exceptionOrNull()!!
        assertEquals(null, Relatorios.mensagem(json))
        val pilha = Relatorios.pilha(json)
        assertFalse(pilha.contains("ana@x.com"))
        assertTrue(pilha.startsWith(json.javaClass.name))
        // nome de classe comprido fica (não tem número)
        assertEquals("at android.service.notification.NotificationListenerService.onBind", Relatorios.limpar("at android.service.notification.NotificationListenerService.onBind"))
    }
}
