package app.corridacerta.dados

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant

/*
 * Freemium (ESCOPO M-E). Grátis para sempre: combustível, custo do veículo,
 * extrato à mão, ganhos e a meta por dia. Pro (assinatura pela Google Play):
 * a automação. O servidor decide quem é Pro; o app guarda a última resposta
 * para funcionar sem internet por até 7 dias.
 */

/** Pro da conta, como vem de GET /v1/me (backend/src/services/assinatura.ts). */
@Serializable
data class SituacaoPro(
    val active: Boolean = false,
    val until: String? = null,
    /** "play" (assinatura) ou "cortesia" (painel). */
    val source: String? = null,
    /** "mensal" ou "anual" (só na assinatura). */
    val plan: String? = null,
    val trial: Boolean = false,
    val autoRenew: Boolean? = null,
)

/** O que o Pro libera, com o texto que aparece no alerta e nas guias. */
enum class RecursoPro(val nome: String, val porque: String) {
    SinalTela("Sinal da oferta pela tela", "Avisa se a corrida compensa antes de você aceitar e guarda a que você aceitou para você conferir."),
    Avisos("Corridas pelos avisos", "Pega o valor das corridas nos avisos da Uber, 99 e iFood, sem digitar."),
    Importar("Importar extrato", "Traz as corridas do pacote de dados da plataforma ou de um print da tela de ganhos."),
    Relatorios("PDF e planilha do mês", "O mês inteiro para guardar, imprimir ou mandar ao contador."),
    Historico("Histórico completo", "Todas as corridas, sem o limite de 3 meses."),
    Metas("Metas e turnos avançados", "Meta própria de semana e mês e lucro por hora online com os turnos."),
}

/** Tudo o que é grátis para sempre (texto das guias). */
val GRATIS = listOf(
    "Postos, preços e mapa, com a comunidade",
    "Custo real do veículo por km",
    "Extrato com corridas à mão e particulares",
    "Lucro do dia, da semana e do mês",
    "Meta por dia com \"faltam R$ X\"",
    "Lembretes de manutenção",
)

/**
 * Preço de tabela (o que a pessoa paga na Play Store). A Google fica com 15% de
 * toda assinatura; o que chega é o líquido (backend/src/domain/planos.ts). Na
 * tela vale o preço que a Play Store devolver (formatado na moeda da pessoa).
 */
object Planos {
    const val PRODUTO = "corrida_certa_pro"
    const val OFERTA_TESTE = "teste-7-dias"
    const val DIAS_TESTE = 7
    const val TAXA_PLAY = 0.15
    const val MENSAL = 9.90
    const val ANUAL = 79.90
    val descontoAnual: Int get() = Math.round((1 - ANUAL / (MENSAL * 12)) * 100).toInt()
}

sealed interface AvisoPro {
    /** O teste ou a assinatura acaba logo (uma vez por período). */
    data class AcabaLogo(val dias: Long, val emTeste: Boolean) : AvisoPro
    /** Acabou: o que parou de funcionar (uma vez). */
    data object Acabou : AvisoPro
}

object Pro {
    private const val PREFS = "pro"
    private val json = Json { ignoreUnknownKeys = true }
    private val _estado = MutableStateFlow(SituacaoPro())
    val estado: StateFlow<SituacaoPro> = _estado

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun carregar(c: Context) {
        val s = prefs(c).getString("situacao", null)?.let { runCatching { json.decodeFromString(SituacaoPro.serializer(), it) }.getOrNull() }
        if (s != null) _estado.value = s
    }

    /** Resposta nova do servidor. */
    fun atualizar(c: Context, s: SituacaoPro, agora: Instant = Instant.now()) {
        _estado.value = s
        prefs(c).edit {
            putString("situacao", json.encodeToString(SituacaoPro.serializer(), s))
            putLong("conferido_em", agora.toEpochMilli())
            if (ativoEm(s, agora)) putBoolean("ja_foi_pro", true)
        }
    }

    /** Saiu da conta: o Pro era dela, não do celular. */
    fun limpar(c: Context) {
        _estado.value = SituacaoPro()
        prefs(c).edit { clear() }
    }

    fun ativoEm(s: SituacaoPro, agora: Instant): Boolean =
        s.active && (s.until?.let { runCatching { Instant.parse(it) }.getOrNull() }?.isAfter(agora) ?: true)

    /**
     * Vale o Pro? Sem internet, vale a última resposta por até 7 dias (e nunca
     * depois da data de fim que o servidor mandou). Com internet, o
     * [ConferirPro] renova a resposta a cada 12 h, mesmo sem abrir o app.
     */
    fun ativo(c: Context, agora: Instant = Instant.now()): Boolean {
        // versão de teste para amigos: tudo liberado, sem pagar
        if (app.corridacerta.util.ModoTeste.versaoDeTeste) return true
        if (_estado.value == SituacaoPro()) carregar(c)
        val conferido = Instant.ofEpochMilli(prefs(c).getLong("conferido_em", 0))
        if (Duration.between(conferido, agora) > Duration.ofDays(7)) return false
        return ativoEm(_estado.value, agora)
    }

    fun libera(c: Context, @Suppress("UNUSED_PARAMETER") recurso: RecursoPro): Boolean = ativo(c)

    /** Aviso para mostrar agora (e marca como visto). */
    fun avisoPendente(c: Context, agora: Instant = Instant.now()): AvisoPro? {
        val s = _estado.value
        val p = prefs(c)
        val ate = s.until?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (ativoEm(s, agora) && ate != null && s.autoRenew != true) {
            val faltam = Duration.between(agora, ate).toHours()
            val chave = "aviso_logo_${ate.epochSecond}"
            if (faltam in 0..48 && !p.getBoolean(chave, false)) {
                p.edit { putBoolean(chave, true) }
                return AvisoPro.AcabaLogo(maxOf(1, (faltam + 23) / 24), s.trial)
            }
        }
        if (!ativoEm(s, agora) && p.getBoolean("ja_foi_pro", false) && !p.getBoolean("aviso_fim_visto", false)) {
            p.edit { putBoolean("aviso_fim_visto", true) }
            return AvisoPro.Acabou
        }
        if (ativoEm(s, agora)) p.edit { putBoolean("aviso_fim_visto", false) }
        return null
    }
}
