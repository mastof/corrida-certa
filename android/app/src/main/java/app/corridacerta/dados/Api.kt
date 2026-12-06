package app.corridacerta.dados

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException


/* ---------- formatos do backend (backend/src/api/server.ts) ---------- */

/** Usuário anônimo (backend/src/services/users.ts → publicProfile). */
@Serializable
data class Usuario(
    val id: String,
    val reputation: Int,
    val level: String,
    val voteWeight: Double,
    val name: String? = null,
    /** Caminho relativo da foto (com versão), ou null sem foto. */
    val photoUrl: String? = null,
    /** Só vem em GET /v1/me (fica ao lado de "user" na resposta). */
    val inactivity: Inatividade? = null,
    /** Só vem em GET /v1/me: o Pro da conta (Freemium). */
    val pro: SituacaoPro? = null,
)

/** Perda de pontos por inatividade (backend/src/domain/rules.ts → INATIVIDADE). */
@Serializable
data class Inatividade(
    val lastActivityAt: String,
    /** null quando não há pontos a perder. */
    val nextLossAt: String? = null,
    val pointsPerWeek: Int,
    val graceDays: Int,
)

@Serializable
data class Sessao(val user: Usuario, val token: String, val email: String? = null)

@Serializable
private data class RespostaEu(val user: Usuario, val inactivity: Inatividade? = null, val email: String? = null, val pro: SituacaoPro? = null)

@Serializable
private data class CorpoCompra(val productId: String, val purchaseToken: String)

@Serializable
private data class RespostaCompra(val pro: SituacaoPro)

@Serializable
private data class CorpoConta(val email: String, val password: String)

@Serializable
private data class CorpoEmail(val email: String)

@Serializable
private data class CorpoTroca(val email: String, val code: String, val password: String)

@Serializable
private data class RespostaVeiculo(val vehicle: JsonObject? = null, val updatedAt: String? = null)

@Serializable
private data class CorpoVeiculo(val vehicle: JsonObject)

@Serializable
private data class RespostaCorridas(val rides: List<Corrida>)

@Serializable
private data class RespostaCorrida(val ride: Corrida)

@Serializable
data class Ponto(val lat: Double, val lng: Double)

/** Preço resolvido: o mais recente válido entre comunidade, Google e ANP. */
@Serializable
/** Preço resolvido; `author` só vem quando o preço é da comunidade. */
data class Preco(val price: Double, val source: String, val observedAt: String, val author: Autor? = null)

@Serializable
data class ReportePendente(
    val contributionId: Int,
    val author: Autor? = null,
    val fuel: String,
    val price: Double,
    val score: Double,
    val requiredScore: Double,
    val createdAt: String,
)

@Serializable
data class Posto(
    val id: Int,
    val name: String,
    val brand: String? = null,
    val address: String? = null,
    val neighborhood: String? = null,
    val municipality: String? = null,
    val uf: String? = null,
    val location: Ponto? = null,
    val status: String = "active",
    val distanceM: Int? = null,
    val prices: Map<String, Preco> = emptyMap(),
    val pendingReports: List<ReportePendente> = emptyList(),
)

@Serializable
private data class RespostaPerto(val stations: List<Posto>)

@Serializable
data class PrecoPorFonte(val fuel: String, val source: String, val price: Double, val observedAt: String)

@Serializable
data class DetalhePosto(
    val station: Posto,
    val prices: Map<String, Preco>,
    val sources: List<PrecoPorFonte>,
    val pendingReports: List<ReportePendente>,
    val rating: ResumoAvaliacoes? = null,
)

/* ---------- avaliações (backend/src/services/avaliacoes.ts) ---------- */

@Serializable
data class ItemMarcado(val tag: String, val label: String, val count: Int = 0)

@Serializable
data class Autor(val id: String, val name: String? = null, val level: String, val photoUrl: String? = null)

@Serializable
data class Avaliacao(
    val id: Int,
    val rating: Int,
    val tags: List<ItemMarcado> = emptyList(),
    val comment: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val author: Autor,
)

@Serializable
data class ResumoAvaliacoes(
    val average: Double? = null,
    val count: Int = 0,
    val tags: List<ItemMarcado> = emptyList(),
    val recent: List<Avaliacao> = emptyList(),
)

@Serializable
private data class RespostaAvaliacao(val review: Avaliacao)

@Serializable
private data class RespostaAvaliacoes(val reviews: List<Avaliacao>)

@Serializable
private data class CorpoAvaliacao(val rating: Int, val tags: List<String>, val comment: String?, val position: Ponto)


@Serializable
data class ResultadoDenuncia(val hidden: Boolean)

@Serializable
data class Contribuicao(
    val id: Int,
    val kind: String,
    val stationId: Int? = null,
    val status: String,
    val fuel: String? = null,
    val price: Double? = null,
    val score: Double,
    val requiredScore: Double,
    val suspicious: Boolean = false,
)

@Serializable
data class ResultadoContribuicao(val result: String, val contribution: Contribuicao)

@Serializable
private data class RespostaVoto(val contribution: Contribuicao)

@Serializable
data class PendenteProxima(
    val id: Int,
    val author: Autor? = null,
    val kind: String,
    val stationId: Int? = null,
    val stationName: String? = null,
    val fuel: String? = null,
    val price: Double? = null,
    val location: Ponto,
    val distanceM: Int,
    val score: Double,
    val requiredScore: Double,
    val createdAt: String,
)

@Serializable
private data class RespostaPendentes(val contributions: List<PendenteProxima>)

@Serializable
private data class CorpoPreco(val kind: String = "price", val stationId: Int, val fuel: String, val price: Double, val position: Ponto)

@Serializable
private data class CorpoPosto(val kind: String, val stationId: Int, val position: Ponto, val location: Ponto? = null)

@Serializable
private data class CorpoVoto(val vote: Int, val position: Ponto)

/**
 * Erro HTTP do backend. `codigo` é o campo "error" (ex.: too_far, already_reported)
 * e `mensagem` o texto em português que o backend já manda.
 */
class ErroApi(val status: Int, val codigo: String?, val mensagem: String?, val distanciaM: Int? = null, val diasRestantes: Int? = null) :
    IOException("HTTP $status ${codigo ?: ""}: ${mensagem ?: ""}") {
    constructor(status: Int, mensagem: String) : this(status, null, mensagem)

    /** A sessão da conta com e-mail acabou: só entrando de novo. */
    val sessaoExpirada: Boolean get() = codigo == SESSAO_EXPIRADA
}

/** Código do erro quando a sessão da conta com e-mail acabou (token recusado). */
const val SESSAO_EXPIRADA = "session_expired"
const val MENSAGEM_SESSAO_EXPIRADA = "Entre de novo"

/** Limite de pedidos ao paginar o extrato (100 mil corridas). */
private const val MAXIMO_PAGINAS = 100

/* ---------- contratos ---------- */

interface ApiConta {
    suspend fun criarUsuario(): Sessao
    suspend fun eu(token: String): Usuario
    suspend fun servidorNoAr(): Boolean
    /** null ou vazio remove o nome. */
    suspend fun definirNome(token: String, nome: String?): Usuario = throw UnsupportedOperationException()
    suspend fun enviarFoto(token: String, bytes: ByteArray, mime: String): Usuario = throw UnsupportedOperationException()
    suspend fun removerFoto(token: String): Usuario = throw UnsupportedOperationException()
    /** Com token anônimo, e-mail e senha vão para o mesmo usuário (pontos ficam). */
    suspend fun registrar(tokenAtual: String?, email: String, senha: String): Sessao = throw UnsupportedOperationException()
    suspend fun entrar(email: String, senha: String): Sessao = throw UnsupportedOperationException()
    /** Esqueci a senha: o servidor manda um código de 6 dígitos para o e-mail (responde igual exista ou não a conta). */
    suspend fun pedirCodigo(email: String): Unit = throw UnsupportedOperationException()
    /** Troca a senha com o código; os outros celulares saem da conta. */
    suspend fun redefinirSenha(email: String, codigo: String, senha: String): Sessao = throw UnsupportedOperationException()
    /** Apaga a conta no servidor (corridas, veículo, foto, e-mail). Conta com e-mail pede a senha; errada = 403. */
    suspend fun apagarConta(token: String, senha: String?): Unit = throw UnsupportedOperationException()
    /** Configuração do veículo guardada na conta (JSON inteiro). */
    suspend fun lerVeiculo(token: String): JsonObject? = null
    suspend fun salvarVeiculo(token: String, veiculo: JsonObject) {}
}

/** Extrato de corridas (backend/src/services/corridas.ts). */
interface ApiCorridas {
    suspend fun corridas(token: String, de: String, ate: String): List<Corrida>
    suspend fun salvarCorrida(token: String, c: Corrida): Corrida
    suspend fun apagarCorrida(token: String, id: String)
}

interface ApiPostos {
    suspend fun perto(lat: Double, lng: Double, raioM: Int, combustivel: String?, ordem: String): List<Posto>
    suspend fun posto(id: Int): DetalhePosto
    suspend fun informarPreco(token: String, postoId: Int, combustivel: String, precoReais: Double, onde: Ponto): ResultadoContribuicao
    suspend fun votar(token: String, contribuicaoId: Int, confere: Boolean, onde: Ponto): Contribuicao
    suspend fun pendentesPerto(token: String, onde: Ponto, raioM: Int = 1000): List<PendenteProxima>
    /** Posto fechou: precisa estar a até 300 m. */
    suspend fun informarFechado(token: String, postoId: Int, onde: Ponto): ResultadoContribuicao
    /** Pino errado: propõe a posição atual de quem está no posto como a certa. */
    suspend fun corrigirPino(token: String, postoId: Int, onde: Ponto): ResultadoContribuicao
    /** Só estando no posto (300 m); refazer só depois de 30 dias. */
    suspend fun avaliar(token: String, postoId: Int, nota: Int, itens: List<String>, comentario: String?, onde: Ponto): Avaliacao
    suspend fun avaliacoes(postoId: Int, limite: Int = 20, deslocamento: Int = 0): List<Avaliacao>
    suspend fun denunciar(token: String, avaliacaoId: Int): ResultadoDenuncia
    /** Baixa a foto de um caminho relativo vindo da API (photoUrl). */
    suspend fun baixarFoto(caminho: String): ByteArray
}

class CorridaApi(
    baseUrl: String,
    private val http: OkHttpClient = Rede.http,
    /** Quantas corridas o servidor devolve no máximo por pedido (backend/src/services/corridas.ts). */
    private val limiteCorridas: Int = 1000,
) : ApiConta, ApiPostos, ApiCorridas {
    private val base: HttpUrl = baseUrl.toHttpUrl()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
    private val tipoJson = "application/json; charset=utf-8".toMediaType()

    /**
     * O servidor recusou o token (401 num pedido com token): a conta decide o
     * que fazer. Devolve true quando a sessão da conta com e-mail acabou.
     */
    @Volatile var aoRecusarToken: ((token: String) -> Boolean)? = null

    private fun url(caminho: String, vararg consulta: Pair<String, Any?>): HttpUrl =
        base.newBuilder().addPathSegments(caminho.trimStart('/')).apply {
            for ((k, v) in consulta) if (v != null) addQueryParameter(k, v.toString())
        }.build()

    private suspend fun executar(req: Request): String = withContext(Dispatchers.IO) {
        http.newCall(req).execute().use { res ->
            val corpo = res.body.string()
            if (!res.isSuccessful) {
                val erro = runCatching { json.decodeFromString(JsonObject.serializer(), corpo) }.getOrNull()
                // 401 com token (fora de entrar/criar conta) = token que não vale mais
                val token = req.header("Authorization")?.removePrefix("Bearer ")
                if (res.code == 401 && token != null && !req.url.encodedPath.startsWith("/v1/auth/") && aoRecusarToken?.invoke(token) == true) {
                    throw ErroApi(401, SESSAO_EXPIRADA, MENSAGEM_SESSAO_EXPIRADA)
                }
                throw ErroApi(
                    res.code,
                    erro?.get("error")?.jsonPrimitive?.content,
                    erro?.get("message")?.jsonPrimitive?.content, // nunca o corpo cru (HTML de proxy, JSON)
                    erro?.get("distanceM")?.jsonPrimitive?.intOrNull,
                    erro?.get("daysLeft")?.jsonPrimitive?.intOrNull,
                )
            }
            corpo
        }
    }

    private fun Request.Builder.comToken(token: String) = header("Authorization", "Bearer $token")

    override suspend fun criarUsuario(): Sessao {
        val req = Request.Builder().url(url("v1/users")).post(ByteArray(0).toRequestBody()).build()
        return json.decodeFromString(Sessao.serializer(), executar(req))
    }

    override suspend fun eu(token: String): Usuario {
        val req = Request.Builder().url(url("v1/me")).comToken(token).build()
        val r = json.decodeFromString(RespostaEu.serializer(), executar(req))
        return r.user.copy(inactivity = r.inactivity, pro = r.pro)
    }

    override suspend fun registrar(tokenAtual: String?, email: String, senha: String): Sessao {
        val corpo = json.encodeToString(CorpoConta.serializer(), CorpoConta(email, senha))
        val req = Request.Builder().url(url("v1/auth/register")).apply { if (tokenAtual != null) comToken(tokenAtual) }.post(corpo.toRequestBody(tipoJson)).build()
        return json.decodeFromString(Sessao.serializer(), executar(req))
    }

    override suspend fun entrar(email: String, senha: String): Sessao {
        val corpo = json.encodeToString(CorpoConta.serializer(), CorpoConta(email, senha))
        val req = Request.Builder().url(url("v1/auth/login")).post(corpo.toRequestBody(tipoJson)).build()
        return json.decodeFromString(Sessao.serializer(), executar(req))
    }

    override suspend fun pedirCodigo(email: String) {
        val corpo = json.encodeToString(CorpoEmail.serializer(), CorpoEmail(email))
        executar(Request.Builder().url(url("v1/auth/forgot")).post(corpo.toRequestBody(tipoJson)).build())
    }

    override suspend fun redefinirSenha(email: String, codigo: String, senha: String): Sessao {
        val corpo = json.encodeToString(CorpoTroca.serializer(), CorpoTroca(email, codigo, senha))
        val req = Request.Builder().url(url("v1/auth/reset")).post(corpo.toRequestBody(tipoJson)).build()
        return json.decodeFromString(Sessao.serializer(), executar(req))
    }

    override suspend fun lerVeiculo(token: String): JsonObject? {
        val req = Request.Builder().url(url("v1/me/vehicle")).comToken(token).build()
        return json.decodeFromString(RespostaVeiculo.serializer(), executar(req)).vehicle
    }

    override suspend fun salvarVeiculo(token: String, veiculo: JsonObject) {
        val corpo = json.encodeToString(CorpoVeiculo.serializer(), CorpoVeiculo(veiculo))
        executar(Request.Builder().url(url("v1/me/vehicle")).comToken(token).put(corpo.toRequestBody(tipoJson)).build())
    }

    /**
     * Corridas de [de] (inclusive) até [ate] (exclusive), mais recentes primeiro.
     * O servidor corta em [limiteCorridas] por pedido (as mais recentes): com a
     * página cheia, pede de novo até a mais antiga que veio, e tira as repetidas
     * pelo id. Assim o mês, o PDF, a planilha e a importação veem todas.
     */
    override suspend fun corridas(token: String, de: String, ate: String): List<Corrida> {
        val todas = LinkedHashMap<String, Corrida>()
        var fim = ate
        repeat(MAXIMO_PAGINAS) {
            val req = Request.Builder().url(url("v1/rides", "from" to de, "to" to fim)).comToken(token).build()
            val pagina = json.decodeFromString(RespostaCorridas.serializer(), executar(req)).rides
            pagina.forEach { todas.putIfAbsent(it.id, it) }
            if (pagina.size < limiteCorridas) return todas.values.toList()
            val maisAntiga = pagina.mapNotNull { runCatching { java.time.Instant.parse(it.startedAt) }.getOrNull() }.minOrNull()
                ?: return todas.values.toList()
            // inclui o instante da mais antiga (+1 ms): corridas no mesmo instante podem ter ficado fora da página
            val proximo = maisAntiga.plusMillis(1)
            val fimAtual = runCatching { java.time.Instant.parse(fim) }.getOrNull()
            fim = (if (fimAtual == null || proximo.isBefore(fimAtual)) proximo else maisAntiga).toString()
        }
        return todas.values.toList()
    }

    override suspend fun salvarCorrida(token: String, c: Corrida): Corrida {
        val corpo = json.encodeToString(Corrida.serializer(), c)
        val req = Request.Builder().url(url("v1/rides/${c.id}")).comToken(token).put(corpo.toRequestBody(tipoJson)).build()
        return json.decodeFromString(RespostaCorrida.serializer(), executar(req)).ride
    }

    override suspend fun apagarCorrida(token: String, id: String) {
        executar(Request.Builder().url(url("v1/rides/$id")).comToken(token).delete().build())
    }

    /** Relatório de erro (JSON já montado). Token opcional: sem conta também manda. */
    suspend fun enviarErro(token: String?, corpoJson: String) {
        executar(Request.Builder().url(url("v1/errors")).apply { if (token != null) comToken(token) }.post(corpoJson.toRequestBody(tipoJson)).build())
    }

    /** Compra feita na Play: o servidor confere com a Google e devolve o Pro da conta. */
    suspend fun registrarCompraPlay(token: String, productId: String, purchaseToken: String): SituacaoPro {
        val corpo = json.encodeToString(CorpoCompra.serializer(), CorpoCompra(productId, purchaseToken)).toRequestBody(tipoJson)
        return json.decodeFromString(RespostaCompra.serializer(), executar(Request.Builder().url(url("v1/billing/play")).comToken(token).post(corpo).build())).pro
    }

    override suspend fun servidorNoAr(): Boolean =
        try {
            executar(Request.Builder().url(url("health")).build()).contains("\"ok\":true")
        } catch (_: IOException) {
            false
        }

    override suspend fun perto(lat: Double, lng: Double, raioM: Int, combustivel: String?, ordem: String): List<Posto> {
        val req = Request.Builder()
            .url(url("v1/stations/nearby", "lat" to lat, "lng" to lng, "radius" to raioM, "fuel" to combustivel, "sort" to ordem))
            .build()
        return json.decodeFromString(RespostaPerto.serializer(), executar(req)).stations
    }

    override suspend fun posto(id: Int): DetalhePosto =
        json.decodeFromString(DetalhePosto.serializer(), executar(Request.Builder().url(url("v1/stations/$id")).build()))

    override suspend fun informarPreco(token: String, postoId: Int, combustivel: String, precoReais: Double, onde: Ponto): ResultadoContribuicao {
        val corpo = json.encodeToString(CorpoPreco.serializer(), CorpoPreco(stationId = postoId, fuel = combustivel, price = precoReais, position = onde))
        val req = Request.Builder().url(url("v1/contributions")).comToken(token).post(corpo.toRequestBody(tipoJson)).build()
        return json.decodeFromString(ResultadoContribuicao.serializer(), executar(req))
    }

    override suspend fun votar(token: String, contribuicaoId: Int, confere: Boolean, onde: Ponto): Contribuicao {
        val corpo = json.encodeToString(CorpoVoto.serializer(), CorpoVoto(if (confere) 1 else -1, onde))
        val req = Request.Builder().url(url("v1/contributions/$contribuicaoId/votes")).comToken(token).post(corpo.toRequestBody(tipoJson)).build()
        return json.decodeFromString(RespostaVoto.serializer(), executar(req)).contribution
    }

    private suspend fun contribuirPosto(token: String, corpo: CorpoPosto): ResultadoContribuicao {
        val texto = json.encodeToString(CorpoPosto.serializer(), corpo)
        val req = Request.Builder().url(url("v1/contributions")).comToken(token).post(texto.toRequestBody(tipoJson)).build()
        return json.decodeFromString(ResultadoContribuicao.serializer(), executar(req))
    }

    override suspend fun informarFechado(token: String, postoId: Int, onde: Ponto) =
        contribuirPosto(token, CorpoPosto("station_closed", postoId, onde))

    override suspend fun corrigirPino(token: String, postoId: Int, onde: Ponto) =
        contribuirPosto(token, CorpoPosto("station_location", postoId, onde, location = onde))

    override suspend fun apagarConta(token: String, senha: String?) {
        val corpo = JsonObject(senha?.let { mapOf("password" to JsonPrimitive(it)) } ?: emptyMap()).toString()
        executar(Request.Builder().url(url("v1/me")).comToken(token).delete(corpo.toRequestBody(tipoJson)).build())
    }

    override suspend fun definirNome(token: String, nome: String?): Usuario {
        // sem nome vai `{"name":null}` (o servidor exige o campo); o json geral omitiria o null
        val corpo = JsonObject(mapOf("name" to JsonPrimitive(nome?.takeIf { it.isNotBlank() }))).toString()
        val req = Request.Builder().url(url("v1/me")).comToken(token).patch(corpo.toRequestBody(tipoJson)).build()
        return json.decodeFromString(RespostaEu.serializer(), executar(req)).user
    }

    override suspend fun enviarFoto(token: String, bytes: ByteArray, mime: String): Usuario {
        val req = Request.Builder().url(url("v1/me/photo")).comToken(token).put(bytes.toRequestBody(mime.toMediaType())).build()
        return json.decodeFromString(RespostaEu.serializer(), executar(req)).user
    }

    override suspend fun removerFoto(token: String): Usuario {
        val req = Request.Builder().url(url("v1/me/photo")).comToken(token).delete().build()
        return json.decodeFromString(RespostaEu.serializer(), executar(req)).user
    }

    override suspend fun avaliar(token: String, postoId: Int, nota: Int, itens: List<String>, comentario: String?, onde: Ponto): Avaliacao {
        val corpo = json.encodeToString(CorpoAvaliacao.serializer(), CorpoAvaliacao(nota, itens, comentario?.takeIf { it.isNotBlank() }, onde))
        val req = Request.Builder().url(url("v1/stations/$postoId/reviews")).comToken(token).post(corpo.toRequestBody(tipoJson)).build()
        return json.decodeFromString(RespostaAvaliacao.serializer(), executar(req)).review
    }

    override suspend fun avaliacoes(postoId: Int, limite: Int, deslocamento: Int): List<Avaliacao> {
        val req = Request.Builder().url(url("v1/stations/$postoId/reviews", "limit" to limite, "offset" to deslocamento)).build()
        return json.decodeFromString(RespostaAvaliacoes.serializer(), executar(req)).reviews
    }

    override suspend fun denunciar(token: String, avaliacaoId: Int): ResultadoDenuncia {
        val req = Request.Builder().url(url("v1/reviews/$avaliacaoId/reports")).comToken(token).post(ByteArray(0).toRequestBody()).build()
        return json.decodeFromString(ResultadoDenuncia.serializer(), executar(req))
    }

    override suspend fun baixarFoto(caminho: String): ByteArray = withContext(Dispatchers.IO) {
        val alvo = base.resolve(caminho) ?: throw IOException("endereço de foto inválido: $caminho")
        http.newCall(Request.Builder().url(alvo).build()).execute().use { res ->
            if (!res.isSuccessful) throw ErroApi(res.code, "foto: HTTP ${res.code}")
            res.body.bytes()
        }
    }

    override suspend fun pendentesPerto(token: String, onde: Ponto, raioM: Int): List<PendenteProxima> {
        val req = Request.Builder().url(url("v1/contributions/nearby", "lat" to onde.lat, "lng" to onde.lng, "radius" to raioM)).comToken(token).build()
        return json.decodeFromString(RespostaPendentes.serializer(), executar(req)).contributions
    }

}
