package app.corridacerta.dados

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Onde o token da conta anônima fica guardado no aparelho. */
interface GuardaToken {
    fun ler(): String?
    fun salvar(token: String?)
    /** E-mail da conta com senha; null = ainda anônimo (ou saiu). */
    fun lerEmail(): String? = null
    fun salvarEmail(email: String?) {}
    /** Este celular já teve conta com e-mail: daqui em diante, nada de conta anônima nova. */
    fun teveConta(): Boolean = lerEmail() != null
    fun marcarTeveConta() {}
}

class GuardaTokenPreferencias(contexto: Context) : GuardaToken {
    private val prefs = contexto.applicationContext.getSharedPreferences("conta", Context.MODE_PRIVATE)
    override fun ler(): String? = prefs.getString("token", null)
    override fun salvar(token: String?) {
        prefs.edit { if (token == null) remove("token") else putString("token", token) }
    }
    override fun lerEmail(): String? = prefs.getString("email", null)
    override fun salvarEmail(email: String?) {
        prefs.edit { if (email == null) remove("email") else putString("email", email) }
    }
    override fun teveConta(): Boolean = prefs.getBoolean("teve_conta", false) || lerEmail() != null
    override fun marcarTeveConta() { prefs.edit { putBoolean("teve_conta", true) } }
}

/**
 * Conta com e-mail e senha (e, antes dela, a anônima). Conta anônima só é
 * criada num celular que nunca teve conta com e-mail: se o servidor recusar o
 * token de uma conta com e-mail (senha trocada em outro celular, conta
 * apagada), a sessão acaba e a pessoa entra de novo; corrida, voto e compra
 * nunca vão para uma conta anônima órfã.
 *
 * [aoLimparConta] apaga os dados locais da conta (fila "a conferir", turnos,
 * Pro...): roda ao sair e ao entrar com outro e-mail.
 */
class ContaRepositorio(
    private val api: ApiConta,
    private val guarda: GuardaToken,
    private val aoLimparConta: () -> Unit = {},
) {
    private val criando = Mutex()
    private val _sessaoExpirada = MutableStateFlow(false)

    /** A sessão da conta com e-mail acabou: a tela volta para "Entrar". */
    val sessaoExpirada: StateFlow<Boolean> = _sessaoExpirada

    /** Tem conta com e-mail e senha neste celular (senão o app abre nas boas-vindas). */
    val temConta: Boolean get() = guarda.lerEmail() != null && guarda.ler() != null
    /** E-mail da conta (fica depois da sessão expirar, para entrar de novo). */
    val email: String? get() = guarda.lerEmail()
    /** Teve conta, mas a sessão acabou (o app abre em "Entrar"). */
    val precisaEntrar: Boolean get() = guarda.lerEmail() != null && guarda.ler() == null

    /** Cria a conta; o token anônimo que já existir vai junto (pontos e avaliações ficam). */
    suspend fun registrar(email: String, senha: String): Sessao =
        api.registrar(guarda.ler(), email, senha).also { guardar(it, email) }

    suspend fun entrar(email: String, senha: String): Sessao =
        api.entrar(email, senha).also { guardar(it, email) }

    suspend fun pedirCodigo(email: String) = api.pedirCodigo(email.trim())

    /** Senha nova com o código do e-mail: já entra, com o token novo. */
    suspend fun redefinirSenha(email: String, codigo: String, senha: String): Sessao =
        api.redefinirSenha(email.trim(), codigo.trim(), senha).also { guardar(it, email) }

    /** Sai da conta neste celular e apaga os dados locais dela (o veículo fica). */
    fun sair() {
        if (guarda.teveConta()) guarda.marcarTeveConta() // vale também para quem entrou antes desta marca existir
        guarda.salvar(null)
        guarda.salvarEmail(null)
        _sessaoExpirada.value = false
        aoLimparConta()
    }

    /**
     * Apaga a conta no servidor e, deu certo, tudo dela neste celular (como sair).
     * O veículo fica: é do carro, e a próxima conta pode aproveitar.
     */
    suspend fun apagarConta(senha: String?) {
        val token = guarda.ler() ?: throw ErroApi(401, "session_expired", "Entre de novo")
        api.apagarConta(token, senha?.takeIf { it.isNotEmpty() })
        sair()
    }

    private fun guardar(s: Sessao, email: String) {
        val novo = s.email ?: email.trim().lowercase()
        val anterior = guarda.lerEmail()
        // entrou com outra conta (depois da sessão expirar): o que era da anterior não fica
        if (anterior != null && !anterior.equals(novo, ignoreCase = true)) aoLimparConta()
        guarda.salvar(s.token)
        guarda.salvarEmail(novo)
        guarda.marcarTeveConta()
        _sessaoExpirada.value = false
    }

    /**
     * O servidor recusou [token]. Conta com e-mail: a sessão acaba (devolve
     * true). Anônima: esquece o token, para [garantirToken] criar outra.
     */
    fun tokenRecusado(token: String): Boolean {
        val atual = guarda.ler()
        // outro pedido chegou antes: já expirou (sem token) ou já tem token novo
        if (atual != token) return atual == null && guarda.teveConta()
        guarda.salvar(null)
        if (!guarda.teveConta()) return false
        _sessaoExpirada.value = true
        return true
    }

    suspend fun garantirToken(): String {
        guarda.ler()?.let { return it }
        return criando.withLock {
            guarda.ler()?.let { return@withLock it }
            // quem já teve conta com e-mail neste celular entra de novo; conta anônima aqui seria órfã
            if (guarda.teveConta()) {
                _sessaoExpirada.value = true
                throw ErroApi(401, SESSAO_EXPIRADA, MENSAGEM_SESSAO_EXPIRADA)
            }
            api.criarUsuario().token.also(guarda::salvar)
        }
    }

    suspend fun perfil(): Usuario {
        val token = garantirToken()
        return try {
            api.eu(token)
        } catch (e: ErroApi) {
            if (e.status != 401 || e.sessaoExpirada) throw e
            // a CorridaApi já avisa pelo aoRecusarToken; aqui vale para qualquer ApiConta
            if (tokenRecusado(token)) throw ErroApi(401, SESSAO_EXPIRADA, MENSAGEM_SESSAO_EXPIRADA)
            api.eu(garantirToken())
        }
    }
}

/** Nome, foto e "quem sou eu". */
suspend fun ContaRepositorio.definirNome(api: ApiConta, nome: String?): Usuario = api.definirNome(garantirToken(), nome)
suspend fun ContaRepositorio.enviarFoto(api: ApiConta, jpeg: ByteArray): Usuario = api.enviarFoto(garantirToken(), jpeg, "image/jpeg")
suspend fun ContaRepositorio.removerFoto(api: ApiConta): Usuario = api.removerFoto(garantirToken())

/** O token é "id.assinatura" ou "id.vN.assinatura" (backend/src/api/auth.ts): o id vem antes do primeiro ponto. */
suspend fun ContaRepositorio.meuId(): String = idDoToken(garantirToken())

fun idDoToken(token: String): String = token.substringBefore('.')
