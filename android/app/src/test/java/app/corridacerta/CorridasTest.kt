package app.corridacerta

import app.corridacerta.dados.ContaRepositorio
import app.corridacerta.dados.Corrida
import app.corridacerta.dados.CorridaApi
import app.corridacerta.dados.Extrato
import app.corridacerta.dados.GuardaToken
import app.corridacerta.dados.Periodo
import app.corridacerta.dados.Sinal
import app.corridacerta.ui.telas.entrada.pareceEmail
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ExtratoTest {
    private fun c(valor: Double, km: Double, embarque: Double = 0.0, min: Int? = null, em: String = "2026-12-05T19:40:00Z") =
        Corrida("id", em, "Uber", valor, km, embarque, min)

    @Test
    fun `sobra desconta km da corrida e do embarque`() {
        val r = c(24.90, 8.4, 1.2)
        assertEquals(24.90 - 9.6 * 0.76, Extrato.sobra(r, 0.76), 1e-9)
    }

    @Test
    fun `sinal pela regra por km, com 15 por cento de folga`() {
        assertEquals(Sinal.Compensou, Extrato.sinal(c(24.90, 8.4, 1.2), 2.0)) // 2,59/km
        assertEquals(Sinal.Perto, Extrato.sinal(c(14.10, 6.0, 1.5), 2.0)) // 1,88/km
        assertEquals(Sinal.NaoCompensou, Extrato.sinal(c(9.80, 3.1, 2.8), 2.0)) // 1,66/km
        assertEquals(Sinal.Compensou, Extrato.sinal(c(30.0, 0.0), 2.0)) // sem km: não julga
    }

    @Test
    fun `resumo do periodo`() {
        val lista = listOf(c(24.90, 8.4, 1.2, 22), c(9.80, 3.1, 2.8, 14))
        val r = Extrato.resumo(lista, 0.76)
        assertEquals(34.70, r.recebido, 1e-9)
        assertEquals(15.5 * 0.76, r.custo, 1e-9)
        assertEquals(34.70 / 15.5, r.recebidoPorKm!!, 1e-9)
        assertEquals((34.70 - 15.5 * 0.76) / (36 / 60.0), r.sobraPorHora!!, 1e-9)
        assertNull(Extrato.resumo(listOf(c(10.0, 2.0)), 0.76).sobraPorHora) // sem minutos, sem "por hora"
    }

    @Test
    fun `periodos no fuso do celular, semana comeca na segunda`() {
        val sp = ZoneId.of("America/Sao_Paulo")
        val agora = Instant.parse("2026-12-05T15:00:00Z") // sábado, 12h em SP
        val (de, ate) = Extrato.intervalo(Periodo.Hoje, agora, sp)
        assertEquals(Instant.parse("2026-12-05T03:00:00Z"), de)
        assertEquals(Instant.parse("2026-12-06T03:00:00Z"), ate)
        assertEquals(Instant.parse("2026-11-30T03:00:00Z"), Extrato.intervalo(Periodo.Semana, agora, sp).first) // segunda 30/11
        assertEquals(Instant.parse("2026-12-01T03:00:00Z"), Extrato.intervalo(Periodo.Mes, agora, sp).first)
    }

    @Test
    fun `agrupa por dia, mais recente primeiro`() {
        val sp = ZoneId.of("America/Sao_Paulo")
        val lista = listOf(c(1.0, 1.0, em = "2026-12-04T23:30:00Z"), c(2.0, 1.0, em = "2026-12-05T02:30:00Z"), c(3.0, 1.0, em = "2026-12-05T18:00:00Z"))
        val dias = Extrato.porDia(lista, sp)
        assertEquals(listOf(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 4)), dias.map { it.first })
        assertEquals(listOf(3.0), dias[0].second.map { it.amount })
        assertEquals(listOf(2.0, 1.0), dias[1].second.map { it.amount }) // 02:30Z ainda é dia 4 em SP
    }

    @Test
    fun `e-mail parecido com e-mail`() {
        assertTrue(pareceEmail("ana@exemplo.com"))
        assertFalse(pareceEmail("ana@exemplo"))
        assertFalse(pareceEmail("ana exemplo.com"))
    }
}

class ApiContaCorridasTest {
    private lateinit var servidor: MockWebServer
    @Before fun subir() { servidor = MockWebServer().apply { start() } }
    @After fun descer() { servidor.close() }
    private fun api() = CorridaApi(servidor.url("/").toString())

    private class GuardaMemoria(var token: String? = null, var email: String? = null) : GuardaToken {
        override fun ler() = token
        override fun salvar(token: String?) { this.token = token }
        override fun lerEmail() = email
        override fun salvarEmail(email: String?) { this.email = email }
    }

    @Test
    fun `registrar leva o token anonimo e guarda token e e-mail`() = runTest {
        servidor.enqueue(MockResponse.Builder().code(201).body("""{"user":{"id":"u1","reputation":40,"level":"novato","voteWeight":1.0},"email":"ana@exemplo.com","token":"u1.sig"}""").build())
        val guarda = GuardaMemoria(token = "anon.sig")
        val conta = ContaRepositorio(api(), guarda)
        assertFalse(conta.temConta)
        conta.registrar("Ana@Exemplo.com", "motorista123")
        val req = servidor.takeRequest()
        assertEquals("/v1/auth/register", req.url.encodedPath)
        assertEquals("Bearer anon.sig", req.headers["Authorization"])
        assertEquals("motorista123", Json.parseToJsonElement(req.body!!.utf8()).jsonObject["password"]!!.jsonPrimitive.content)
        assertTrue(conta.temConta)
        assertEquals("u1.sig", guarda.token)
        assertEquals("ana@exemplo.com", guarda.email)
        conta.sair()
        assertFalse(conta.temConta)
    }

    @Test
    fun `corridas vao e voltam do servidor`() = runTest {
        servidor.enqueue(MockResponse.Builder().code(200).body("""{"ride":{"id":"r1","startedAt":"2026-12-05T19:40:00.000Z","platform":"Uber","amount":24.9,"distanceKm":8.4,"pickupKm":1.2,"minutes":22,"origin":"manual","updatedAt":"x"}}""").build())
        val salva = api().salvarCorrida("t", Corrida("r1", "2026-12-05T19:40:00Z", "Uber", 24.9, 8.4, 1.2, 22))
        val req = servidor.takeRequest()
        assertEquals("PUT", req.method)
        assertEquals("/v1/rides/r1", req.url.encodedPath)
        assertEquals(24.9, salva.amount, 1e-9)

        servidor.enqueue(MockResponse.Builder().code(200).body("""{"rides":[]}""").build())
        assertTrue(api().corridas("t", "2026-12-05T03:00:00Z", "2026-12-06T03:00:00Z").isEmpty())
        assertEquals("2026-12-05T03:00:00Z", servidor.takeRequest().url.queryParameter("from"))
    }
}
