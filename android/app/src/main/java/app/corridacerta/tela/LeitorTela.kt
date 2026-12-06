package app.corridacerta.tela

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.edit
import app.corridacerta.BuildConfig
import app.corridacerta.dados.AceiteDeOferta
import app.corridacerta.dados.Captura
import app.corridacerta.dados.Custo
import app.corridacerta.dados.GuardaDetectadasPreferencias
import app.corridacerta.dados.GuardaVeiculoPreferencias
import app.corridacerta.dados.LeitorOfertas
import app.corridacerta.dados.Oferta
import app.corridacerta.dados.PLATAFORMAS_POR_PACOTE
import app.corridacerta.dados.Veiculo
import app.corridacerta.dados.paraExtrato
import app.corridacerta.notificacoes.AvisoOferta
import java.time.Instant
import java.util.UUID

/** Pacote da tela de teste (só no app de debug): o simulador de oferta. */
/** O próprio app (o simulador de oferta); na versão de teste o pacote termina em ".teste". */
val PACOTE_SIMULADOR: String = BuildConfig.APPLICATION_ID

/** Plataforma do app que está na tela; null = não é app de plataforma (não lê). */
private fun plataformaDoPacote(pacote: String): String? =
    PLATAFORMAS_POR_PACOTE[pacote] ?: if (app.corridacerta.util.ModoTeste.ligado && pacote == PACOTE_SIMULADOR) "Teste" else null

/**
 * Lê a oferta na tela do app da plataforma (serviço de acessibilidade) e só
 * avisa: uma notificação "Essa corrida compensa / deve ser avaliada / não
 * compensa". O motorista aceita ou recusa no app dele, como sempre; o nosso
 * app nunca toca na tela. Se parecer que ele aceitou (aparece a tela de
 * "indo buscar"), a corrida vai para "a conferir" no extrato: ele confirma
 * antes de entrar. Nada da tela sai do celular.
 */
class LeitorTela : AccessibilityService() {
    private val principal = Handler(Looper.getMainLooper())
    private var ofertaAvisada: Oferta? = null
    /** Oferta vista e se a tela de "indo buscar" apareceu depois dela. */
    private val aceite = AceiteDeOferta(ACEITE_MS)
    private var plataformaPendente: String? = null
    private var primeiroPendente = 0L
    private val lerAgora = Runnable { plataformaPendente?.let { plataformaPendente = null; ler(it) } }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        val pacote = e?.packageName?.toString() ?: return
        val plataforma = plataformaDoPacote(pacote) ?: return
        // a tela muda várias vezes por segundo: espera ela assentar e lê uma vez
        // (sem passar de ESPERA_MAXIMA_MS, para o aviso não atrasar numa tela que não para)
        val agora = System.currentTimeMillis()
        if (plataformaPendente == null) primeiroPendente = agora
        plataformaPendente = plataforma
        principal.removeCallbacks(lerAgora)
        principal.postDelayed(lerAgora, if (agora - primeiroPendente >= ESPERA_MAXIMA_MS) 0 else ASSENTAR_MS)
    }

    // um erro na leitura não derruba o leitor: vira relatório (só a pilha; o texto da tela da plataforma nunca vai)
    private fun ler(plataforma: String) {
        try { lerTela() } catch (t: Throwable) { app.corridacerta.erros.RelatorioErros.registrar(t, contexto = mapOf("onde" to "leitor_tela", "plataforma" to plataforma)) }
    }

    private fun lerTela() {
        // sinal da oferta é do Pro: sem Pro, o leitor não lê nada
        if (!app.corridacerta.dados.Pro.ativo(applicationContext)) return
        val raiz = rootInActiveWindow ?: return
        // a janela ativa pode já ser outro app (teclado, WhatsApp...): só lê se for a da plataforma
        val pacote = raiz.packageName?.toString() ?: return
        val plataforma = plataformaDoPacote(pacote) ?: return
        val textos = ArrayList<String>()
        coletar(raiz, textos, 0)
        val oferta = LeitorOfertas.ler(plataforma, textos)
        // modo de captura (opcional): guarda a tela sem nomes nem endereços, para calibrar a leitura
        if (Capturas.ligada(this) && Captura.interessa(textos)) {
            runCatching { Capturas.guardar(this, Captura.montar(Instant.now().toString(), pacote, textos, oferta)) }
        }
        val telaDeAceite = oferta == null && LeitorOfertas.telaDeAceite(textos)
        aceite.ler(plataforma, oferta, telaDeAceite, System.currentTimeMillis())?.let { aceita ->
            ofertaAvisada = null
            guardarAceita(aceita, pacote)
            return
        }
        if (oferta == null || oferta == ofertaAvisada) return
        ofertaAvisada = oferta
        val v = GuardaVeiculoPreferencias(this).ler() ?: Veiculo()
        // sem preço dos postos aqui: vale o último custo por km que o app calculou
        val custoKm = Custo.paraExtrato(v, null) ?: ultimoCustoKm(this)
        AvisoOferta.avisar(this, oferta, LeitorOfertas.avaliar(oferta, custoKm, v.minimoPorKm))
    }

    /**
     * Parece aceita: vai para "a conferir" (como as lidas dos avisos), nunca
     * direto para o extrato. O aviso de "corrida concluída" dela, depois, não
     * entra de novo (Recentes).
     */
    private fun guardarAceita(o: Oferta, pacote: String) {
        val d = LeitorOfertas.comoDetectada(o, pacote, Instant.now().toString(), UUID.randomUUID().toString())
        if (GuardaDetectadasPreferencias(applicationContext).adicionar(d)) {
            Recentes.guardar(applicationContext, d.pacote, d.valor)
            AvisoOferta.aConferir(applicationContext, o)
        }
    }

    private fun coletar(n: AccessibilityNodeInfo, saida: MutableList<String>, nivel: Int) {
        if (nivel > 30 || saida.size > 400) return
        n.text?.toString()?.takeIf { it.isNotBlank() }?.let(saida::add)
        n.contentDescription?.toString()?.takeIf { it.isNotBlank() && it != n.text?.toString() }?.let(saida::add)
        for (i in 0 until n.childCount) n.getChild(i)?.let { coletar(it, saida, nivel + 1) }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        principal.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val ASSENTAR_MS = 250L
        /** Até quanto tempo depois da oferta a tela de "indo buscar" conta como aceite. */
        private const val ACEITE_MS = 60_000L
        private const val ESPERA_MAXIMA_MS = 700L
    }
}

/** Corrida que a tela pôs em "a conferir"; [chave] = o aviso que ela já barrou (null = nenhum ainda). */
data class RecenteTela(val pacote: String, val valor: Double, val em: Long, val chave: String? = null)

/**
 * Corridas que a leitura da tela já pôs em "a conferir": o aviso de "corrida
 * concluída" da mesma plataforma, logo depois, não entra de novo. Cada uma
 * barra um aviso só (e as atualizações dele, pela chave); a próxima corrida
 * de mesmo valor entra normalmente.
 */
object Recentes {
    /** Uma corrida aceita termina, em geral, em menos de 1 h 30. */
    internal const val JANELA_MS = 90 * 60 * 1000L
    /** O valor do aviso pode vir um pouco diferente da oferta (dinâmico, pedágio). */
    internal const val FOLGA_VALOR = 0.10
    private val trava = Any()

    fun guardar(c: Context, pacote: String, valor: Double) = synchronized(trava) {
        val agora = System.currentTimeMillis()
        salvar(c, ler(c).filter { agora - it.em < JANELA_MS } + RecenteTela(pacote, valor, agora))
    }

    /**
     * Já foi registrada pela tela (mesmo app, valor até 10% diferente, na
     * última 1 h 30)? A primeira que casa fica presa a este aviso ([chave]).
     */
    fun jaRegistrada(c: Context, pacote: String, valor: Double, chave: String? = null): Boolean {
        synchronized(trava) {
            // a chave do Android pode ter "|" e ";": guarda só um resumo dela
            val (casou, nova) = casar(ler(c), pacote, valor, chave?.hashCode()?.toString(16), System.currentTimeMillis())
            if (casou) salvar(c, nova)
            return casou
        }
    }

    /** Casa o aviso com a lista: devolve se casou e a lista com a corrida consumida. */
    internal fun casar(lista: List<RecenteTela>, pacote: String, valor: Double, chave: String?, agora: Long): Pair<Boolean, List<RecenteTela>> {
        val validas = lista.filter { agora - it.em in 0 until JANELA_MS }
        // o mesmo aviso de novo (atualizado): continua barrado
        if (chave != null && validas.any { it.pacote == pacote && it.chave == chave }) return true to validas
        val i = validas.indexOfFirst { it.pacote == pacote && it.chave == null && kotlin.math.abs(it.valor - valor) <= it.valor * FOLGA_VALOR }
        if (i < 0) return false to validas
        val consumida = if (chave == null) validas.filterIndexed { j, _ -> j != i } else validas.mapIndexed { j, r -> if (j == i) r.copy(chave = chave) else r }
        return true to consumida
    }

    fun limpar(c: Context) = synchronized(trava) { prefs(c).edit { remove("recentes") } }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("leitor_tela", Context.MODE_PRIVATE)

    private fun salvar(c: Context, lista: List<RecenteTela>) {
        prefs(c).edit { putString("recentes", lista.joinToString(";") { "${it.pacote}|${it.valor}|${it.em}|${it.chave.orEmpty()}" }) }
    }

    private fun ler(c: Context): List<RecenteTela> =
        prefs(c).getString("recentes", null).orEmpty()
            .split(';').mapNotNull { s ->
                // pacote|valor|quando|chave
                val p = s.split('|', limit = 4)
                if (p.size < 3) null
                else RecenteTela(p[0], p[1].toDoubleOrNull() ?: return@mapNotNull null, p[2].toLongOrNull() ?: return@mapNotNull null, p.getOrNull(3)?.ifEmpty { null })
            }
}

/** Último custo por km calculado com o preço dos postos (o serviço não busca a internet). */
fun guardarCustoKm(contexto: Context, custoKm: Double) {
    contexto.getSharedPreferences("leitor_tela", Context.MODE_PRIVATE).edit { putFloat("custo_km", custoKm.toFloat()) }
}

fun ultimoCustoKm(contexto: Context): Double? =
    contexto.getSharedPreferences("leitor_tela", Context.MODE_PRIVATE).getFloat("custo_km", -1f).takeIf { it > 0 }?.toDouble()

/** A leitura pela tela está ligada nas configurações de acessibilidade? */
fun leituraTelaLigada(contexto: Context): Boolean {
    val ligados = Settings.Secure.getString(contexto.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val eu = ComponentName(contexto, LeitorTela::class.java)
    return ligados.split(':').any { ComponentName.unflattenFromString(it) == eu }
}
