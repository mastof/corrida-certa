package app.corridacerta.dados

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Um endereço achado: nome curto para mostrar e o ponto no mapa. */
@kotlinx.serialization.Serializable
data class Lugar(val nome: String, val detalhe: String, val ponto: Ponto)

/** Busca de endereço (texto → lugares) e o caminho inverso (ponto → nome). */
interface Geocodificador {
    suspend fun buscar(texto: String, perto: Ponto?): List<Lugar>?
    suspend fun nomeDe(p: Ponto): String?
}

/**
 * Nominatim (OpenStreetMap). Regras de uso do servidor público: no máximo uma
 * busca por segundo, identificar o app e nada de autocompletar a cada tecla;
 * por isso a tela espera a pessoa parar de digitar e pede 3 letras. Manda só
 * o texto digitado (e a região aproximada para priorizar resultados perto).
 */
class NominatimGeocodificador(
    private val base: String = "https://nominatim.openstreetmap.org",
    private val http: OkHttpClient = Rede.http.newBuilder().callTimeout(8, TimeUnit.SECONDS).build(),
) : Geocodificador {
    private val json = Json { ignoreUnknownKeys = true }
    private val agente = "CorridaCerta/0.1 (app de codigo aberto)"

    override suspend fun buscar(texto: String, perto: Ponto?): List<Lugar>? = withContext(Dispatchers.IO) {
        val t = texto.trim()
        if (t.length < 3) return@withContext emptyList()
        val url = "${base.trimEnd('/')}/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", t)
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("countrycodes", "br")
            .addQueryParameter("limit", "5")
            .apply { perto?.let { addQueryParameter("viewbox", caixa(it)) } }
            .build()
        pedir(url.toString())?.let { runCatching { lerBusca(json.parseToJsonElement(it) as JsonArray) }.getOrNull() }
    }

    override suspend fun nomeDe(p: Ponto): String? = withContext(Dispatchers.IO) {
        val url = "${base.trimEnd('/')}/reverse".toHttpUrl().newBuilder()
            .addQueryParameter("lat", String.format(Locale.US, "%.6f", p.lat))
            .addQueryParameter("lon", String.format(Locale.US, "%.6f", p.lng))
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("zoom", "18")
            .build()
        pedir(url.toString())?.let { runCatching { lerLugar(json.parseToJsonElement(it).jsonObject)?.nome }.getOrNull() }
    }

    private fun pedir(url: String): String? = runCatching {
        val req = Request.Builder().url(url).header("User-Agent", agente).header("Accept-Language", "pt-BR").build()
        http.newCall(req).execute().use { if (it.isSuccessful) it.body.string() else null }
    }.getOrNull()

    companion object {
        /** ~30 km em volta da pessoa: prioriza (não limita) resultados da cidade dela. */
        fun caixa(p: Ponto, graus: Double = 0.3): String =
            String.format(Locale.US, "%.4f,%.4f,%.4f,%.4f", p.lng - graus, p.lat + graus, p.lng + graus, p.lat - graus)

        /** O mapa tem vários objetos no mesmo lugar (praça, ponto, área): mostra cada nome uma vez. */
        fun lerBusca(a: JsonArray): List<Lugar> = a.mapNotNull { runCatching { lerLugar(it.jsonObject) }.getOrNull() }
            .distinctBy { it.nome to it.detalhe }

        /** Um item do Nominatim → "Rua X, 123" + "Bairro · Cidade". */
        fun lerLugar(o: JsonObject): Lugar? {
            val lat = o["lat"]?.jsonPrimitive?.doubleOrNull ?: return null
            val lng = o["lon"]?.jsonPrimitive?.doubleOrNull ?: return null
            val end = o["address"] as? JsonObject
            fun campo(vararg chaves: String) = chaves.firstNotNullOfOrNull { end?.get(it)?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) }
            val rua = campo("road", "pedestrian", "street")
            val numero = campo("house_number")
            val nomeProprio = o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != rua }
            val bairro = campo("suburb", "neighbourhood", "quarter", "city_district")
            val cidade = campo("city", "town", "village", "municipality")
            val enderecoRua = rua?.let { if (numero != null) "$it, $numero" else it }
            // ponto de ônibus etc. já vem com "Avenida X, 123" no nome: não repete a rua
            val partes = if (nomeProprio != null && rua != null && nomeProprio.startsWith(rua)) listOf(nomeProprio)
                else listOfNotNull(nomeProprio, enderecoRua)
            val principal = partes.joinToString(" · ").ifBlank {
                o["display_name"]?.jsonPrimitive?.contentOrNull?.substringBefore(",")?.trim() ?: return null
            }
            val detalhe = listOfNotNull(bairro, cidade).distinct().joinToString(" · ")
            return Lugar(principal, detalhe, Ponto(lat, lng))
        }
    }
}

/** Corrida particular: a conta de A até B, pela rua ou, sem serviço, em linha reta. */
data class Trajeto(val km: Double, val minutos: Int?, val pelaRua: Boolean)

object Particular {
    /** Na linha reta o carro anda ~30% a mais pelas ruas; sem rota não chuta o tempo. */
    const val FATOR_LINHA_RETA = 1.3

    fun deTrecho(t: Trecho): Trajeto =
        Trajeto(arredondar(t.metros / 1000.0), Math.round(t.segundos / 60.0).toInt().coerceAtLeast(1), pelaRua = true)

    fun emLinhaReta(a: Ponto, b: Ponto): Trajeto =
        Trajeto(arredondar(metrosEntre(a, b) / 1000.0 * FATOR_LINHA_RETA), null, pelaRua = false)

    suspend fun calcular(rotas: Rotas?, a: Ponto, b: Ponto): Trajeto =
        rotas?.trecho(a, b)?.let(::deTrecho) ?: emLinhaReta(a, b)

    private fun arredondar(km: Double) = Math.round(km * 10) / 10.0

    fun metrosEntre(a: Ponto, b: Ponto): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(a.lat)) * Math.cos(Math.toRadians(b.lat)) * Math.sin(dLng / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h))
    }
}
