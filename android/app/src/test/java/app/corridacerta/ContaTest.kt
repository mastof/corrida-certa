package app.corridacerta

import app.corridacerta.dados.ApiConta
import app.corridacerta.dados.ContaRepositorio
import app.corridacerta.dados.CorridaApi
import app.corridacerta.dados.ErroApi
import app.corridacerta.dados.GuardaToken
import app.corridacerta.dados.Sessao
import app.corridacerta.dados.Usuario
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CorridaApiTest {
    private lateinit var servidor: MockWebServer

    @Before fun subir() { servidor = MockWebServer().apply { start() } }
    @After fun descer() { servidor.close() }

    private fun api() = CorridaApi(servidor.url("/").toString())

    @Test
    fun `cria usuário anônimo e lê o perfil com o token`() = runTest {
        servidor.enqueue(
            MockResponse.Builder().code(201)
                .body("""{"user":{"id":"u1","reputation":0,"level":"novato","voteWeight":1},"token":"u1.assinatura"}""")
                .build(),
        )
        servidor.enqueue(
            MockResponse.Builder().code(200)
                .body("""{"user":{"id":"u1","reputation":86,"level":"colaborador","voteWeight":1.5,"extra":"ignorado"}}""")
                .build(),
        )
        val sessao = api().criarUsuario()
        assertEquals("u1.assinatura", sessao.token)
        assertEquals("POST", servidor.takeRequest().method)

        val eu = api().eu(sessao.token)
        assertEquals(Usuario("u1", 86, "colaborador", 1.5), eu)
        val req = servidor.takeRequest()
        assertEquals("/v1/me", req.url.encodedPath)
        assertEquals("Bearer u1.assinatura", req.headers["Authorization"])
    }

    @Test
    fun `erro http vira ErroApi com o status`() = runTest {
        servidor.enqueue(MockResponse.Builder().code(401).body("""{"error":"unknown_user"}""").build())
        val erro = runCatching { api().eu("x.y") }.exceptionOrNull()
        assertTrue(erro is ErroApi && erro.status == 401)
    }

    @Test
    fun `saúde do servidor`() = runTest {
        servidor.enqueue(MockResponse.Builder().code(200).body("""{"ok":true}""").build())
        assertTrue(api().servidorNoAr())
        servidor.enqueue(MockResponse.Builder().code(500).build())
        assertFalse(api().servidorNoAr())
    }
}

class ContaRepositorioTest {
    private class GuardaMemoria(var token: String? = null) : GuardaToken {
        override fun ler() = token
        override fun salvar(token: String?) { this.token = token }
    }

    private class ApiFalsa(private val tokensValidos: MutableSet<String> = mutableSetOf()) : ApiConta {
        var criados = 0
        override suspend fun criarUsuario(): Sessao {
            criados++
            val token = "u$criados.sig"
            tokensValidos += token
            return Sessao(Usuario("u$criados", 0, "novato", 1.0), token)
        }
        override suspend fun eu(token: String): Usuario {
            if (token !in tokensValidos) throw ErroApi(401, "unknown_user")
            return Usuario(token.substringBefore('.'), 0, "novato", 1.0)
        }
        override suspend fun servidorNoAr() = true
    }

    @Test
    fun `cria a conta só na primeira vez e reaproveita o token`() = runTest {
        val api = ApiFalsa(); val guarda = GuardaMemoria()
        val conta = ContaRepositorio(api, guarda)
        assertEquals("u1", conta.perfil().id)
        assertEquals("u1", conta.perfil().id)
        assertEquals(1, api.criados)
        assertEquals("u1.sig", guarda.token)
    }

    @Test
    fun `token que o servidor não conhece mais gera conta nova uma vez`() = runTest {
        val api = ApiFalsa(); val guarda = GuardaMemoria("antigo.sig")
        val conta = ContaRepositorio(api, guarda)
        assertEquals("u1", conta.perfil().id)
        assertEquals(1, api.criados)
        assertEquals("u1.sig", guarda.token)
    }
}

class SessaoExpiradaTest {
    private class GuardaMemoria(var token: String? = null, var email: String? = null, var teve: Boolean = false) : GuardaToken {
        override fun ler() = token
        override fun salvar(token: String?) { this.token = token }
        override fun lerEmail() = email
        override fun salvarEmail(email: String?) { this.email = email }
        override fun teveConta() = teve || email != null
        override fun marcarTeveConta() { teve = true }
    }

    private class ApiRecusa : ApiConta {
        var criados = 0
        override suspend fun criarUsuario(): Sessao { criados++; return Sessao(Usuario("anon", 0, "novato", 1.0), "anon.sig") }
        override suspend fun eu(token: String): Usuario = throw ErroApi(401, "unauthorized", "Token ausente ou inválido")
        override suspend fun servidorNoAr() = true
    }

    @Test
    fun `token recusado de conta com e-mail encerra a sessao e nunca cria conta anonima`() = runTest {
        val api = ApiRecusa(); val guarda = GuardaMemoria("u1.v1.sig", "ana@exemplo.com")
        var limpou = 0
        val conta = ContaRepositorio(api, guarda) { limpou++ }
        val erro = runCatching { conta.perfil() }.exceptionOrNull()
        assertTrue(erro is ErroApi && erro.sessaoExpirada)
        assertTrue(conta.sessaoExpirada.value)
        assertFalse(conta.temConta)
        assertTrue(conta.precisaEntrar)
        assertEquals("ana@exemplo.com", conta.email) // fica para entrar de novo
        // nada vai para uma conta anônima órfã: corrida, voto e compra recebem o erro
        val depois = runCatching { conta.garantirToken() }.exceptionOrNull()
        assertTrue(depois is ErroApi && depois.status == 401 && depois.sessaoExpirada)
        assertEquals(0, api.criados)
        assertEquals(0, limpou) // a mesma pessoa pode entrar de novo: a fila "a conferir" fica
    }

    @Test
    fun `depois de sair nao cria conta anonima, e entrar com outro e-mail limpa os dados locais`() = runTest {
        val guarda = GuardaMemoria("u1.sig", "ana@exemplo.com")
        var limpou = 0
        val api = object : ApiConta {
            override suspend fun criarUsuario(): Sessao = error("não devia criar")
            override suspend fun eu(token: String) = Usuario("u2", 0, "novato", 1.0)
            override suspend fun servidorNoAr() = true
            override suspend fun entrar(email: String, senha: String) = Sessao(Usuario("u2", 0, "novato", 1.0), "u2.sig", email)
        }
        val conta = ContaRepositorio(api, guarda) { limpou++ }
        conta.sair()
        assertEquals(1, limpou)
        assertTrue(runCatching { conta.garantirToken() }.exceptionOrNull() is ErroApi)
        conta.entrar("bia@exemplo.com", "senha123")
        assertEquals(1, limpou) // já tinha limpado ao sair
        assertFalse(conta.sessaoExpirada.value)
        assertEquals("u2.sig", conta.garantirToken())

        // sessão expira e entra outra pessoa: o que era da anterior sai
        conta.tokenRecusado("u2.sig")
        assertTrue(conta.sessaoExpirada.value)
        conta.entrar("caio@exemplo.com", "senha123")
        assertEquals(2, limpou)
    }

    @Test
    fun `apagar a conta manda a senha e limpa tudo do celular, senha errada nao limpa nada`() = runTest {
        val guarda = GuardaMemoria("u1.sig", "ana@exemplo.com")
        var limpou = 0
        val senhas = mutableListOf<String?>()
        val api = object : ApiConta {
            override suspend fun criarUsuario(): Sessao = error("não devia criar")
            override suspend fun eu(token: String) = Usuario("u1", 0, "novato", 1.0)
            override suspend fun servidorNoAr() = true
            override suspend fun apagarConta(token: String, senha: String?) {
                senhas += senha
                if (senha != "certa") throw ErroApi(403, "wrong_password", "A senha não confere")
            }
        }
        val conta = ContaRepositorio(api, guarda) { limpou++ }
        assertTrue(runCatching { conta.apagarConta("errada") }.exceptionOrNull() is ErroApi)
        assertEquals(0, limpou)
        assertEquals("u1.sig", conta.garantirToken())
        conta.apagarConta("certa")
        assertEquals(listOf("errada", "certa"), senhas)
        assertEquals(1, limpou)
        assertEquals(null, conta.email)
        assertTrue(runCatching { conta.garantirToken() }.exceptionOrNull() is ErroApi) // não vira anônima sozinha
    }

    @Test
    fun `id da conta vem antes do primeiro ponto, com ou sem versao`() {
        assertEquals("u1", app.corridacerta.dados.idDoToken("u1.assinatura"))
        assertEquals("u1", app.corridacerta.dados.idDoToken("u1.v2.assinatura")) // depois de trocar a senha
    }
}

class CorridaApiSessaoTest {
    private lateinit var servidor: MockWebServer
    @Before fun subir() { servidor = MockWebServer().apply { start() } }
    @After fun descer() { servidor.close() }

    @Test
    fun `401 com token avisa a conta, 401 ao entrar e senha errada`() = runTest {
        val api = CorridaApi(servidor.url("/").toString())
        val recusados = mutableListOf<String>()
        api.aoRecusarToken = { recusados += it; true }
        servidor.enqueue(MockResponse.Builder().code(401).body("""{"error":"unauthorized","message":"Token ausente ou inválido"}""").build())
        val erro = runCatching { api.corridas("u1.v1.sig", "2026-12-01T03:00:00Z", "2026-12-06T03:00:00Z") }.exceptionOrNull()
        assertTrue(erro is ErroApi && erro.sessaoExpirada && erro.mensagem == "Entre de novo")
        assertEquals(listOf("u1.v1.sig"), recusados)

        servidor.enqueue(MockResponse.Builder().code(401).body("""{"error":"invalid_credentials","message":"E-mail ou senha não conferem"}""").build())
        val login = runCatching { api.entrar("ana@exemplo.com", "errada") }.exceptionOrNull()
        assertTrue(login is ErroApi && login.codigo == "invalid_credentials")
        assertEquals(1, recusados.size)
    }

    @Test
    fun `remover o nome manda name null`() = runTest {
        servidor.enqueue(MockResponse.Builder().code(200).body("""{"user":{"id":"u1","reputation":0,"level":"novato","voteWeight":1}}""").build())
        CorridaApi(servidor.url("/").toString()).definirNome("t", "  ")
        val req = servidor.takeRequest()
        assertEquals("PATCH", req.method)
        assertEquals("""{"name":null}""", req.body!!.utf8())
    }

    @Test
    fun `extrato com mais corridas que o limite do servidor vem inteiro`() = runTest {
        fun corrida(id: String, em: String) = """{"id":"$id","startedAt":"$em","platform":"Uber","amount":10,"distanceKm":1,"pickupKm":0,"minutes":null,"origin":"manual"}"""
        // limite 3: a 1ª página vem cheia; a 2ª repete a do mesmo instante (tira pelo id) e traz as mais antigas
        servidor.enqueue(MockResponse.Builder().code(200).body("""{"rides":[${corrida("a", "2026-12-05T20:00:00.000Z")},${corrida("b", "2026-12-05T19:00:00.000Z")},${corrida("c", "2026-12-05T18:00:00.000Z")}]}""").build())
        servidor.enqueue(MockResponse.Builder().code(200).body("""{"rides":[${corrida("c", "2026-12-05T18:00:00.000Z")},${corrida("d", "2026-12-05T18:00:00.000Z")},${corrida("e", "2026-12-05T17:00:00.000Z")}]}""").build())
        servidor.enqueue(MockResponse.Builder().code(200).body("""{"rides":[${corrida("f", "2026-12-05T16:00:00.000Z")}]}""").build())
        val api = CorridaApi(servidor.url("/").toString(), limiteCorridas = 3)
        val todas = api.corridas("t", "2026-12-01T03:00:00Z", "2026-12-06T03:00:00Z")
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), todas.map { it.id })
        assertEquals("2026-12-06T03:00:00Z", servidor.takeRequest().url.queryParameter("to"))
        assertEquals("2026-12-05T18:00:00.001Z", servidor.takeRequest().url.queryParameter("to"))
        val terceira = servidor.takeRequest().url
        assertEquals("2026-12-05T17:00:00.001Z", terceira.queryParameter("to"))
        assertEquals("2026-12-01T03:00:00Z", terceira.queryParameter("from"))
    }
}
