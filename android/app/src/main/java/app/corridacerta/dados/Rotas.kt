package app.corridacerta.dados

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Um trajeto de carro: metros e segundos pela rua. */
data class Trecho(val metros: Double, val segundos: Double)

/** Distância de carro pela rua: "compensa desviar?" e corrida particular de A até B. */
interface Rotas {
    /** Metros pela rua da origem até cada destino (null onde não houver rota); null se o serviço falhar. */
    suspend fun pelaRua(origem: Ponto, destinos: List<Ponto>): List<Double?>?
    /** De A até B pela rua; null se o serviço falhar ou não houver rota. */
    suspend fun trecho(a: Ponto, b: Ponto): Trecho? = null
}

/**
 * OSRM (roteamento do OpenStreetMap), serviço "table": uma chamada só para
 * todos os destinos. O servidor público é de demonstração (uso leve); para
 * lançar, aponte `base` para um OSRM próprio. Manda só as coordenadas.
 */
class RotasOsrm(
    private val base: String = "https://router.project-osrm.org",
    private val http: OkHttpClient = Rede.http.newBuilder().callTimeout(6, TimeUnit.SECONDS).build(),
) : Rotas {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun pelaRua(origem: Ponto, destinos: List<Ponto>): List<Double?>? = withContext(Dispatchers.IO) {
        if (destinos.isEmpty()) return@withContext emptyList()
        val pontos = (listOf(origem) + destinos).joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.lng, it.lat) }
        val req = Request.Builder()
            .url("${base.trimEnd('/')}/table/v1/driving/$pontos?sources=0&annotations=distance")
            .header("User-Agent", "CorridaCerta/0.1 (app de codigo aberto)")
            .build()
        runCatching {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                lerTabela(json.decodeFromString(JsonObject.serializer(), res.body.string()), destinos.size)
            }
        }.getOrNull()
    }

    override suspend fun trecho(a: Ponto, b: Ponto): Trecho? = withContext(Dispatchers.IO) {
        val pontos = listOf(a, b).joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.lng, it.lat) }
        val req = Request.Builder()
            .url("${base.trimEnd('/')}/route/v1/driving/$pontos?overview=false")
            .header("User-Agent", "CorridaCerta/0.1 (app de codigo aberto)")
            .build()
        runCatching {
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                lerRota(json.decodeFromString(JsonObject.serializer(), res.body.string()))
            }
        }.getOrNull()
    }

    companion object {
        /** `{"code":"Ok","routes":[{"distance":8412.3,"duration":1290.1}]}` → Trecho. */
        fun lerRota(o: JsonObject): Trecho? {
            if (o["code"]?.jsonPrimitive?.content != "Ok") return null
            val r = o["routes"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
            val m = r["distance"]?.jsonPrimitive?.doubleOrNull ?: return null
            val sgs = r["duration"]?.jsonPrimitive?.doubleOrNull ?: return null
            return Trecho(m, sgs)
        }

        /** `{"code":"Ok","distances":[[0, d1, d2]]}` → [d1, d2]. */
        fun lerTabela(o: JsonObject, quantos: Int): List<Double?>? {
            if (o["code"]?.jsonPrimitive?.content != "Ok") return null
            val linha = o["distances"]?.jsonArray?.firstOrNull()?.jsonArray ?: return null
            return (1..quantos).map { i -> linha.getOrNull(i)?.jsonPrimitive?.doubleOrNull }
        }
    }
}
