package app.corridacerta

import app.corridacerta.dados.CorridaApi
import app.corridacerta.dados.Inatividade
import app.corridacerta.ui.telas.perfil.avisoDeInatividade
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class InatividadeTest {
    private val ultima = Instant.parse("2026-11-01T12:00:00Z")
    private fun inat(proxima: Instant?) = Inatividade(ultima.toString(), proxima?.toString(), pointsPerWeek = 5, graceDays = 30)
    private fun dias(n: Long) = ultima.plus(Duration.ofDays(n))

    @Test
    fun `longe da perda nao incomoda`() {
        assertNull(avisoDeInatividade(inat(dias(30)), dias(10)))
    }

    @Test
    fun `falta uma semana ou menos, avisa quando perde`() {
        val t = avisoDeInatividade(inat(dias(30)), dias(25))!!
        assertTrue(t, t.contains("Faz 25 dias que você não participa") && t.contains("perde 5 pontos em 5 dias"))
        assertTrue(avisoDeInatividade(inat(dias(30)), dias(29))!!.contains("amanhã"))
    }

    @Test
    fun `ja perdendo, diz quanto por semana`() {
        val t = avisoDeInatividade(inat(dias(44)), dias(40))!!
        assertTrue(t, t.contains("Faz 40 dias") && t.contains("perdendo 5 pontos por semana"))
    }

    @Test
    fun `sem pontos a perder, sem aviso`() {
        assertNull(avisoDeInatividade(inat(null), dias(60)))
    }

    @Test
    fun `perfil le a inatividade ao lado do usuario`() = runTest {
        MockWebServer().use { s ->
            s.start()
            s.enqueue(
                MockResponse.Builder().code(200).body(
                    """{"user":{"id":"u","reputation":60,"level":"colaborador","voteWeight":1.5,"name":null,"photoUrl":null},
                    "inactivity":{"lastActivityAt":"2026-11-01T12:00:00.000Z","nextLossAt":"2026-12-01T12:00:00.000Z","pointsPerWeek":5,"graceDays":30}}""",
                ).build(),
            )
            val u = CorridaApi(s.url("/").toString()).eu("t")
            assertEquals(5, u.inactivity!!.pointsPerWeek)
            assertEquals("2026-12-01T12:00:00.000Z", u.inactivity!!.nextLossAt)
        }
    }

    @Test
    fun `concordância com o número e nível público`() {
        assertEquals("1 ponto", app.corridacerta.util.plural(1, "ponto", "pontos"))
        assertEquals("0 pontos", app.corridacerta.util.plural(0, "ponto", "pontos"))
        assertEquals("-1 ponto", app.corridacerta.util.plural(-1, "ponto", "pontos"))
        assertEquals("Novato", app.corridacerta.util.nivelPublico("suspeito"))
        assertEquals("Motorista", app.corridacerta.util.nomeDoNivel("super_user"))
        assertEquals("por m³", app.corridacerta.util.Combustivel.Gnv.porUnidade)
    }
}
