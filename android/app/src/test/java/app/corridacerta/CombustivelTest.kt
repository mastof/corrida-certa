package app.corridacerta

import app.corridacerta.dados.CorridaApi
import app.corridacerta.dados.ErroApi
import app.corridacerta.dados.Ponto
import app.corridacerta.util.TecladoPreco
import app.corridacerta.util.distancia
import app.corridacerta.util.idade
import app.corridacerta.util.nomeDaBandeira
import app.corridacerta.util.nomeDoPosto
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class TextosTest {
    @Test
    fun `nome do posto sem razão social gritando`() {
        assertEquals("Centro Automotivo Dinamite", nomeDoPosto("CENTRO AUTOMOTIVO DINAMITE LTDA"))
        assertEquals("Auto Posto 13 Cruz de Malta", nomeDoPosto("AUTO POSTO 13 CRUZ DE MALTA LTDA - ME"))
        assertEquals("Posto BR da Paulista", nomeDoPosto("POSTO BR DA PAULISTA EIRELI"))
        assertEquals("Anubis Servicos Automotivos", nomeDoPosto("ANUBIS SERVICOS AUTOMOTIVOS LTDA ."))
        // nome terminado em "s" não pode perder a letra
        assertEquals("Posto dos Amigos", nomeDoPosto("POSTO DOS AMIGOS"))
        assertEquals("Shell Consolação", nomeDoPosto("Shell Consolação")) // já veio bem escrito
        assertEquals("Ipiranga", nomeDaBandeira("IPIRANGA"))
        assertEquals("Bandeira branca", nomeDaBandeira("BANDEIRA BRANCA"))
        assertNull(nomeDaBandeira(" "))
    }

    @Test
    fun `nome do combustível na frase, com sigla e artigo certos`() {
        assertEquals("O diesel S10", app.corridacerta.util.Combustivel.DieselS10.comArtigo)
        assertEquals("A gasolina", app.corridacerta.util.Combustivel.Gasolina.comArtigo)
        assertEquals("A gasolina aditivada", app.corridacerta.util.Combustivel.Aditivada.comArtigo)
        assertEquals("O GNV", app.corridacerta.util.Combustivel.Gnv.comArtigo)
        assertEquals("diesel S10", app.corridacerta.util.Combustivel.DieselS10.emFrase)
    }

    @Test
    fun `teclado da bomba`() {
        var d = ""
        for (t in listOf("6", "0", "9", "9", "1")) d = TecladoPreco.teclar(d, t) // o 5º dígito é ignorado
        assertEquals("6099", d)
        assertEquals("6,099", TecladoPreco.visor(d))
        assertEquals(6.099, TecladoPreco.valor(d)!!, 1e-9)
        d = TecladoPreco.teclar(d, "apagar")
        assertEquals("6,090", TecladoPreco.visor(d)) // "609" vale 6,090
        assertEquals(6.09, TecladoPreco.valor(d)!!, 1e-9)
        assertEquals(4700, TecladoPreco.milesimos("47"))
        assertEquals("4,700", TecladoPreco.visor("47"))
        assertEquals(4790, TecladoPreco.milesimos("479"))
        assertEquals("6,___", TecladoPreco.visor("6"))
        assertNull(TecladoPreco.valor("6"))
        assertEquals("", TecladoPreco.teclar(d, "limpar"))
        assertEquals("_,___", TecladoPreco.visor(""))
    }

    @Test
    fun `idade e distância`() {
        val agora = Instant.parse("2026-12-05T15:00:00Z")
        assertEquals("agora", idade("2026-12-05T14:59:30Z", agora))
        assertEquals("há 20 min", idade("2026-12-05T14:40:00Z", agora))
        assertEquals("há 2 h", idade("2026-12-05T13:00:00Z", agora))
        assertEquals("ontem", idade("2026-12-04T10:00:00Z", agora))
        assertEquals("há 4 dias", idade("2026-12-01T15:00:00Z", agora))
        assertEquals("450\u00A0m", distancia(450))
        assertEquals("1,5\u00A0km", distancia(1530))
    }
}

class ApiPostosTest {
    private lateinit var servidor: MockWebServer
    @Before fun subir() { servidor = MockWebServer().apply { start() } }
    @After fun descer() { servidor.close() }
    private fun api() = CorridaApi(servidor.url("/").toString())

    @Test
    fun `postos perto com preço, fonte e pendências`() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(200).body(
                """{"stations":[{"id":7,"name":"AUTO POSTO PAULISTA LTDA","brand":"IPIRANGA","address":"AVENIDA PAULISTA, 1000",
                "neighborhood":null,"municipality":"SAO PAULO","uf":"SP","location":{"lat":-23.56,"lng":-46.65},"status":"active","distanceM":450,
                "prices":{"GASOLINA":{"price":6.099,"source":"user","observedAt":"2026-12-05T12:00:00.000Z"}},
                "pendingReports":[{"contributionId":3,"fuel":"ETANOL","price":4.19,"score":1,"requiredScore":3,"createdAt":"2026-12-05T14:40:00.000Z"}]}]}""",
            ).build(),
        )
        val postos = api().perto(-23.56, -46.65, 3000, "GASOLINA", "distance")
        assertEquals(1, postos.size)
        assertEquals(6.099, postos[0].prices.getValue("GASOLINA").price, 1e-9)
        assertEquals("ETANOL", postos[0].pendingReports[0].fuel)
        val url = servidor.takeRequest().url
        assertEquals("/v1/stations/nearby", url.encodedPath)
        assertEquals("GASOLINA", url.queryParameter("fuel"))
        assertEquals("3000", url.queryParameter("radius"))
    }

    @Test
    fun `informar preço manda posição e preço em reais`() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(201).body(
                """{"result":"created","contribution":{"id":9,"kind":"price","stationId":7,"status":"pending","fuel":"GASOLINA","price":6.09,"score":1,"requiredScore":3,"suspicious":false,"createdAt":"x","expiresAt":"y"}}""",
            ).build(),
        )
        val r = api().informarPreco("u.sig", 7, "GASOLINA", 6.09, Ponto(-23.56, -46.65))
        assertEquals("created", r.result)
        val req = servidor.takeRequest()
        assertEquals("Bearer u.sig", req.headers["Authorization"])
        val corpo = Json.parseToJsonElement(req.body!!.utf8()).jsonObject
        assertEquals("price", corpo.getValue("kind").jsonPrimitive.content)
        assertEquals("6.09", corpo.getValue("price").jsonPrimitive.content)
        assertEquals("-23.56", corpo.getValue("position").jsonObject.getValue("lat").jsonPrimitive.content)
    }

    @Test
    fun `erro longe demais chega com mensagem e distância`() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(403)
                .body("""{"error":"too_far","message":"Você precisa estar a até 300 m do posto para informar o preço","distanceM":1820}""")
                .build(),
        )
        val e = runCatching { api().votar("u.sig", 3, true, Ponto(0.0, 0.0)) }.exceptionOrNull()
        assertTrue(e is ErroApi)
        e as ErroApi
        assertEquals("too_far", e.codigo)
        assertEquals(1820, e.distanciaM)
        assertTrue(e.mensagem!!.startsWith("Você precisa estar"))
    }
}
