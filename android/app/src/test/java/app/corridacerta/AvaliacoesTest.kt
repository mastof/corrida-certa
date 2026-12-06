package app.corridacerta

import app.corridacerta.dados.CorridaApi
import app.corridacerta.dados.ErroApi
import app.corridacerta.dados.Ponto
import app.corridacerta.ui.componentes.iniciais
import app.corridacerta.ui.telas.perfil.preenchimentoDaRota
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PerfilTest {
    @Test
    fun `iniciais do nome`() {
        assertEquals("AL", iniciais("Ana Lima"))
        assertEquals("AS", iniciais("  ana   maria  souza "))
        assertEquals("R", iniciais("Rafa"))
        assertNull(iniciais(null))
        assertNull(iniciais("   "))
    }

    @Test
    fun `estrada pintada sobe com os pontos e nunca passa do fim`() {
        val pontos = listOf(-10, 0, 25, 50, 86, 199, 200, 999)
        val f = pontos.map(::preenchimentoDaRota)
        assertTrue(f.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(1f, preenchimentoDaRota(200))
        assertEquals(1f, preenchimentoDaRota(999))
        assertTrue(preenchimentoDaRota(86) in 0.5f..0.85f) // colaborador: na metade de cima
    }
}

class ApiAvaliacoesTest {
    private lateinit var servidor: MockWebServer
    @Before fun subir() { servidor = MockWebServer().apply { start() } }
    @After fun descer() { servidor.close() }
    private fun api() = CorridaApi(servidor.url("/").toString())

    @Test
    fun `detalhe do posto traz o resumo das avaliações`() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(200).body(
                """{"station":{"id":7,"name":"POSTO X LTDA"},"prices":{},"sources":[],"pendingReports":[],
                "rating":{"average":4.3,"count":38,"tags":[{"tag":"pix","label":"Aceita Pix","count":30}],
                "recent":[{"id":1,"rating":5,"tags":[{"tag":"calibrador","label":"Calibrador funciona"}],"comment":"Bom",
                "createdAt":"2026-12-05T10:00:00.000Z","updatedAt":"2026-12-05T10:00:00.000Z",
                "author":{"id":"u1","name":"Rafael S.","level":"confiavel","photoUrl":"/v1/users/u1/photo?v=1"}}]}}""",
            ).build(),
        )
        val r = api().posto(7).rating!!
        assertEquals(4.3, r.average!!, 1e-9)
        assertEquals(38, r.count)
        assertEquals("Aceita Pix", r.tags[0].label)
        assertEquals("Rafael S.", r.recent[0].author.name)
    }

    @Test
    fun `preço e pendência trazem quem informou, ANP vem sem autor`() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(200).body(
                """{"station":{"id":7,"name":"POSTO X LTDA"},
                "prices":{"GASOLINA":{"price":6.09,"source":"user","observedAt":"2026-12-05T10:00:00.000Z",
                  "author":{"id":"u1","name":"Ana Lima","level":"novato","photoUrl":"/v1/users/u1/photo?v=1"}},
                  "ETANOL":{"price":4.19,"source":"anp","observedAt":"2026-12-01T10:00:00.000Z","author":null}},
                "sources":[],
                "pendingReports":[{"contributionId":3,"fuel":"DIESEL","price":6.5,"score":1,"requiredScore":3,
                  "createdAt":"2026-12-05T10:00:00.000Z","author":{"id":"u2","name":null,"level":"novato","photoUrl":null}}]}""",
            ).build(),
        )
        val d = api().posto(7)
        assertEquals("Ana Lima", d.prices["GASOLINA"]!!.author!!.name)
        assertNull(d.prices["ETANOL"]!!.author)
        val p = d.pendingReports[0].author!!
        assertEquals("u2", p.id)
        assertNull(p.name)
        assertNull(p.photoUrl)
    }

    @Test
    fun `avaliar manda nota, itens, comentário e posição`() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(201).body(
                """{"review":{"id":9,"rating":4,"tags":[],"comment":null,"createdAt":"x","updatedAt":"x","author":{"id":"u","level":"novato"}}}""",
            ).build(),
        )
        api().avaliar("u.sig", 7, 4, listOf("pix", "banheiro"), "  ", Ponto(-23.5, -46.6))
        val req = servidor.takeRequest()
        assertEquals("/v1/stations/7/reviews", req.url.encodedPath)
        val corpo = Json.parseToJsonElement(req.body!!.utf8()).jsonObject
        assertEquals("4", corpo.getValue("rating").jsonPrimitive.content)
        assertEquals(listOf("pix", "banheiro"), corpo.getValue("tags").jsonArray.map { it.jsonPrimitive.content })
        assertTrue("comentário em branco não vai", corpo["comment"] == null || corpo["comment"].toString() == "null")
    }

    @Test
    fun `já avaliou, erro traz os dias que faltam`() = runTest {
        servidor.enqueue(MockResponse.Builder().code(409).body("""{"error":"recently_reviewed","message":"Você já avaliou este posto.","daysLeft":12}""").build())
        val e = runCatching { api().avaliar("u.sig", 7, 5, emptyList(), null, Ponto(0.0, 0.0)) }.exceptionOrNull() as ErroApi
        assertEquals("recently_reviewed", e.codigo)
        assertEquals(12, e.diasRestantes)
    }

    @Test
    fun `foto vai crua como image-jpeg e volta pelo caminho relativo`() = runTest {
        servidor.enqueue(MockResponse.Builder().code(200).body("""{"user":{"id":"u","reputation":0,"level":"novato","voteWeight":1,"name":"Ana","photoUrl":"/v1/users/u/photo?v=5"}}""").build())
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0x00)
        val u = api().enviarFoto("u.sig", jpeg, "image/jpeg")
        val req = servidor.takeRequest()
        assertEquals("PUT", req.method)
        assertEquals("image/jpeg", req.headers["Content-Type"])
        assertArrayEquals(jpeg, req.body!!.toByteArray())

        servidor.enqueue(MockResponse.Builder().code(200).body(okio.Buffer().write(jpeg)).build())
        assertArrayEquals(jpeg, api().baixarFoto(u.photoUrl!!))
        assertEquals("/v1/users/u/photo", servidor.takeRequest().url.encodedPath)
    }
}
