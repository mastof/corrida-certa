package app.corridacerta.dados

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant

/*
 * Registro pelas notificações. Uber, 99 e iFood não entregam as corridas para
 * outros apps; o que dá para ler é o aviso que eles mesmos mostram. A leitura é
 * de propósito desconfiada: só aviso de corrida concluída com valor em reais, e
 * mesmo assim a corrida vai para "a conferir" e só entra no extrato quando a
 * pessoa confirma.
 */

/** Pacotes conhecidos → nome da plataforma. A pessoa também pode escolher outro app. */
val PLATAFORMAS_POR_PACOTE = mapOf(
    "com.ubercab.driver" to "Uber",
    "com.app99.driver" to "99",
    "br.com.ifood.driver.app" to "iFood",
    "sinet.startup.inDriver" to "inDrive",
)

/** Corrida lida de uma notificação, esperando a pessoa conferir. */
@Serializable
data class Detectada(
    val id: String,
    val pacote: String,
    val plataforma: String,
    val em: String,
    val valor: Double,
    val km: Double? = null,
    val minutos: Int? = null,
    /** O texto do aviso, para a pessoa conferir de onde veio. */
    val trecho: String,
    /** Km até o embarque (só a leitura da tela traz). */
    val embarqueKm: Double? = null,
    /** "notificacao" ou "tela": de onde a corrida foi lida. */
    val origem: String = "notificacao",
    /** Chave do aviso no Android (StatusBarNotification.key): o mesmo aviso atualizado tem a mesma. */
    val chave: String? = null,
) {
    fun comoCorrida(): Corrida = Corrida(id, em, plataforma, valor, km ?: 0.0, embarqueKm ?: 0.0, minutos, origin = origem)
}

object LeitorCorridas {
    private val DINHEIRO = Regex("""R\$\s?(\d{1,3}(?:\.\d{3})*|\d+),(\d{2})""")
    private val KM = Regex("""(\d+(?:[.,]\d+)?)\s?km\b""", RegexOption.IGNORE_CASE)
    private val MINUTOS = Regex("""(\d{1,3})\s?min""", RegexOption.IGNORE_CASE)

    /** Precisa parecer corrida/entrega terminada. */
    private val CONCLUIDA = listOf("conclu", "finaliz", "encerrad", "entregue", "você ganhou", "voce ganhou", "você recebeu", "voce recebeu", "ganhos da viagem", "ganhos da corrida")
    /** Oferta, chamada ou propaganda não é corrida feita. */
    private val NAO_E_CORRIDA = listOf("oferta", "aceitar", "aceite", "solicita", "chamada", "nova viagem", "nova corrida", "bônus", "bonus", "promo", "ganhe", "desconto", "cupom", "indique", "meta")

    /**
     * Lê um aviso. Devolve null quando não parece corrida concluída com valor.
     * `plataforma` é o nome do app (conhecido ou o rótulo que o Android dá).
     */
    fun ler(pacote: String, plataforma: String, titulo: String?, texto: String?, quando: Instant, id: String, chave: String? = null): Detectada? {
        val tudo = listOfNotNull(titulo, texto).joinToString(" · ").replace(' ', ' ').trim()
        if (tudo.isEmpty()) return null
        val minusculo = tudo.lowercase()
        if (NAO_E_CORRIDA.any { it in minusculo }) return null
        if (CONCLUIDA.none { it in minusculo }) return null
        val dinheiro = DINHEIRO.find(tudo) ?: return null
        val valor = (dinheiro.groupValues[1].replace(".", "") + "." + dinheiro.groupValues[2]).toDoubleOrNull() ?: return null
        if (valor <= 0 || valor > 2000) return null
        val km = KM.find(tudo)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in 0.1..1000.0 }
        val minutos = MINUTOS.find(tudo)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..600 }
        return Detectada(id, pacote, plataforma, quando.toString(), valor, km, minutos, tudo.take(160), chave = chave)
    }

    /**
     * O mesmo aviso costuma ser atualizado ou entregue de novo. Com a chave do
     * aviso: mesma chave e mesma hora (entregue de novo), ou mesma chave e
     * mesmo valor em até 2 min (atualizado), é a mesma corrida; chaves
     * diferentes são corridas diferentes, mesmo com o valor igual (entregas
     * de valor fixo). Sem chave (filas antigas): mesmo app e valor em 15 min.
     */
    fun repetida(nova: Detectada, existentes: List<Detectada>): Boolean = existentes.any {
        if (it.pacote != nova.pacote) return@any false
        val intervalo = runCatching { Duration.between(Instant.parse(it.em), Instant.parse(nova.em)).abs() }.getOrNull() ?: return@any false
        when {
            it.chave != null && nova.chave != null ->
                it.chave == nova.chave && (intervalo.isZero || (it.valor == nova.valor && intervalo <= Duration.ofMinutes(2)))
            it.chave == null && nova.chave == null -> it.valor == nova.valor && intervalo <= Duration.ofMinutes(15)
            else -> false
        }
    }
}

/* ---------------- fila "a conferir" ---------------- */

/**
 * Fila "a conferir". O leitor da tela, o dos avisos e as telas mexem nela ao
 * mesmo tempo: quem lê e grava junto usa [adicionar], [adicionarTodas] ou
 * [remover] (com trava), nunca `ler()` + `salvar()`.
 */
interface GuardaDetectadas {
    fun ler(): List<Detectada>
    fun salvar(lista: List<Detectada>)
    fun adicionar(d: Detectada): Boolean {
        val atual = ler()
        if (LeitorCorridas.repetida(d, atual)) return false
        salvar((atual + d).takeLast(MAXIMO_A_CONFERIR))
        return true
    }
    /** Várias de uma vez (importação); as de id já na fila ficam de fora. Devolve quantas entraram. */
    fun adicionarTodas(novas: List<Detectada>): Int {
        val atual = ler()
        val ids = atual.mapTo(HashSet()) { it.id }
        val entram = novas.filter { it.id !in ids }
        if (entram.isNotEmpty()) salvar((atual + entram).takeLast(MAXIMO_A_CONFERIR))
        return entram.size
    }
    fun remover(id: String) = salvar(ler().filterNot { it.id == id })
}

const val MAXIMO_A_CONFERIR = 200

/** Uma trava para o processo inteiro (serviços e telas criam cada um a sua guarda). */
private val TRAVA_A_CONFERIR = Any()

class GuardaDetectadasPreferencias(contexto: Context) : GuardaDetectadas {
    private val prefs = contexto.applicationContext.getSharedPreferences("detectadas", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serial = ListSerializer(Detectada.serializer())

    override fun ler(): List<Detectada> = synchronized(TRAVA_A_CONFERIR) {
        prefs.getString("lista", null)?.let { runCatching { json.decodeFromString(serial, it) }.getOrNull() } ?: emptyList()
    }

    override fun salvar(lista: List<Detectada>) = synchronized(TRAVA_A_CONFERIR) {
        prefs.edit { putString("lista", json.encodeToString(serial, lista)) }
    }

    override fun adicionar(d: Detectada): Boolean = synchronized(TRAVA_A_CONFERIR) { super.adicionar(d) }
    override fun adicionarTodas(novas: List<Detectada>): Int = synchronized(TRAVA_A_CONFERIR) { super.adicionarTodas(novas) }
    override fun remover(id: String) = synchronized(TRAVA_A_CONFERIR) { super.remover(id) }
}

class GuardaDetectadasNaMemoria(private var lista: List<Detectada> = emptyList()) : GuardaDetectadas {
    override fun ler() = lista
    override fun salvar(lista: List<Detectada>) { this.lista = lista }
}
