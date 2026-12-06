package app.corridacerta

import app.corridacerta.dados.NominatimGeocodificador
import app.corridacerta.dados.Particular
import app.corridacerta.dados.Ponto
import app.corridacerta.dados.Rotas
import app.corridacerta.dados.RotasOsrm
import app.corridacerta.dados.Trecho
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticularTest {
    private val a = Ponto(-23.5505, -46.6333) // Sé
    private val b = Ponto(-23.5614, -46.6559) // Paulista

    @Test
    fun `rota do OSRM vira km com uma casa e minutos`() {
        val o = Json.parseToJsonElement("""{"code":"Ok","routes":[{"distance":8412.3,"duration":1290.1}]}""") as JsonObject
        val t = RotasOsrm.lerRota(o)!!
        val tr = Particular.deTrecho(t)
        assertEquals(8.4, tr.km, 1e-9)
        assertEquals(22, tr.minutos)
        assertTrue(tr.pelaRua)
        assertNull(RotasOsrm.lerRota(Json.parseToJsonElement("""{"code":"NoRoute","routes":[]}""") as JsonObject))
    }

    @Test
    fun `sem servico de rota usa linha reta com folga e sem minutos`() = runBlocking {
        val semRota = object : Rotas {
            override suspend fun pelaRua(origem: Ponto, destinos: List<Ponto>): List<Double?>? = null
        }
        val tr = Particular.calcular(semRota, a, b)
        assertFalse(tr.pelaRua)
        assertNull(tr.minutos)
        // ~2,6 km em linha reta × 1,3
        assertEquals(Math.round(Particular.metrosEntre(a, b) / 100 * 1.3) / 10.0, tr.km, 0.11)
        assertTrue(tr.km in 3.0..3.8)
    }

    @Test
    fun `com rota usa o trecho`() = runBlocking {
        val rotas = object : Rotas {
            override suspend fun pelaRua(origem: Ponto, destinos: List<Ponto>): List<Double?>? = null
            override suspend fun trecho(a: Ponto, b: Ponto) = Trecho(4049.0, 610.0)
        }
        val tr = Particular.calcular(rotas, a, b)
        assertEquals(4.0, tr.km, 1e-9)
        assertEquals(10, tr.minutos)
    }

    @Test
    fun `resposta do Nominatim vira nome curto e bairro`() {
        val arr = Json.parseToJsonElement(
            """[
              {"lat":"-23.5614","lon":"-46.6559","name":"","display_name":"1578, Avenida Paulista, Bela Vista, São Paulo, ...",
               "address":{"house_number":"1578","road":"Avenida Paulista","suburb":"Bela Vista","city":"São Paulo"}},
              {"lat":"-23.5874","lon":"-46.6576","name":"Parque Ibirapuera","display_name":"Parque Ibirapuera, Vila Mariana, São Paulo",
               "address":{"park":"Parque Ibirapuera","suburb":"Vila Mariana","city":"São Paulo"}},
              {"lat":"-23.5616","lon":"-46.6565","name":"Avenida Paulista, 1578","display_name":"...",
               "address":{"house_number":"1600","road":"Avenida Paulista","suburb":"Cerqueira César","city":"São Paulo"}},
              {"lat":"-23.5615","lon":"-46.6566","name":"Avenida Paulista, 1578","display_name":"...",
               "address":{"house_number":"1600","road":"Avenida Paulista","suburb":"Cerqueira César","city":"São Paulo"}},
              {"lat":"x","lon":"-46"}
            ]""",
        ) as JsonArray
        val l = NominatimGeocodificador.lerBusca(arr)
        assertEquals(3, l.size)
        assertEquals("Avenida Paulista, 1578", l[2].nome)
        assertEquals("Avenida Paulista, 1578", l[0].nome)
        assertEquals("Bela Vista · São Paulo", l[0].detalhe)
        assertEquals("Parque Ibirapuera", l[1].nome)
        assertEquals(-23.5874, l[1].ponto.lat, 1e-9)
    }

    @Test
    fun `caixa de busca em volta da pessoa`() {
        assertEquals("-46.9333,-23.2505,-46.3333,-23.8505", NominatimGeocodificador.caixa(a))
    }
}
