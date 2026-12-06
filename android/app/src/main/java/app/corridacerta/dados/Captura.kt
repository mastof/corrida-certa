package app.corridacerta.dados

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Modo de captura: guarda, no celular, os textos que o leitor viu nas telas
 * das plataformas, para calibrar a leitura com ofertas reais. Nomes, ruas e
 * bairros, telefones e placas viram "•••": ficam valores em R$, números
 * curtos, unidades e as palavras que descrevem a oferta. A pessoa decide se
 * exporta o arquivo e para quem manda.
 */
@Serializable
data class TelaCapturada(
    val em: String,
    val pacote: String,
    val textos: List<String>,
    /** O que o leitor entendeu (null = não achou oferta). */
    val lido: String? = null,
)

object Captura {
    const val MAXIMO = 400

    /** Palavras que ajudam a entender a tela e não identificam ninguém. */
    private val PALAVRAS = setOf(
        "r$", "km", "m", "min", "h", "hora", "horas", "de", "da", "do", "a", "o", "e", "em", "para", "por", "até", "ate", "com", "sem", "ou",
        "viagem", "viagens", "corrida", "corridas", "entrega", "entregas", "pedido", "pedidos", "coleta", "embarque", "destino", "distância", "distancia",
        "passageiro", "passageira", "cliente", "restaurante", "loja", "você", "voce", "está", "esta", "online", "offline", "procurando",
        "aceitar", "aceite", "recusar", "recusa", "ignorar", "nova", "novo", "toque", "deslize", "confirmar", "chamada", "solicitação", "solicitacao",
        "est", "estimativa", "ganho", "ganhos", "dinâmico", "dinamico", "tarifa", "valor", "total", "adicional", "bônus", "bonus", "promoção", "promocao",
        "concluída", "concluida", "finalizada", "como", "foi", "avalie", "encontro", "parada", "paradas", "pagamento", "dinheiro", "cartão", "cartao", "pix",
        "uberx", "uber", "comfort", "black", "flash", "moto", "juntos", "envios", "99", "99pop", "99taxi", "99moto", "pop", "táxi", "taxi", "plus",
        "indrive", "ifood", "rota", "minutos", "quilômetros", "quilometros", "longe", "perto", "aqui", "agora", "ver", "detalhes", "mapa", "nota",
    )
    private val TOKEN = Regex("""[\p{L}][\p{L}'’.-]*""")
    /** Sequência de dígitos com separadores (telefone, CEP, placa, CPF, nº do pedido); "R$" antes = dinheiro. */
    private val DIGITOS = Regex("""(R\$\s*)?\d[\d\s().\-]*\d""")
    /** Mais que isso de dígitos seguidos já identifica alguém; valor, km, min e nº da casa têm menos. */
    private const val DIGITOS_MAXIMO = 4

    /**
     * "Rua Augusta, 1200 · Maria" → "••• •••, 1200 · •••"; "4 min (1,2 km) de distância" fica igual.
     * Números longos (telefone, CEP, placa, pedido) viram "•••"; valores em R$ ficam.
     */
    fun anonimizar(texto: String): String {
        val semNumeros = DIGITOS.replace(texto) { m ->
            if (m.groupValues[1].isNotEmpty() || m.value.count(Char::isDigit) <= DIGITOS_MAXIMO) m.value else "•••"
        }
        return TOKEN.replace(semNumeros) { m ->
            val palavra = m.value.trimEnd('.')
            if (palavra.lowercase() in PALAVRAS || palavra.length <= 1) m.value else "•••"
        }
    }

    /** Uma tela vale guardar se parece ter números de corrida (R$, km ou min). */
    fun interessa(textos: List<String>): Boolean {
        val t = textos.joinToString(" ").lowercase()
        return "r$" in t || Regex("""\d\s*(km|min)\b""").containsMatchIn(t)
    }

    fun montar(emIso: String, pacote: String, textos: List<String>, oferta: Oferta?): TelaCapturada =
        TelaCapturada(
            em = emIso,
            pacote = pacote,
            textos = textos.map(::anonimizar).filter { it.isNotBlank() }.take(80),
            lido = oferta?.let { "valor ${it.valor} · embarque ${it.kmEmbarque ?: "-"} km/${it.minEmbarque ?: "-"} min · viagem ${it.kmViagem} km/${it.minViagem ?: "-"} min" },
        )

    private val json = Json { encodeDefaults = false }

    /** Arquivo para mandar: uma tela por linha (JSON), mais recentes no fim. */
    fun exportar(telas: List<TelaCapturada>): String =
        buildString {
            appendLine("# Corrida Certa · telas capturadas (sem nomes nem endereços) · ${telas.size} telas")
            telas.forEach { appendLine(json.encodeToString(TelaCapturada.serializer(), it)) }
        }
}
