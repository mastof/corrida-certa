package app.corridacerta.dados

import java.text.Normalizer

/** Oferta de corrida lida na tela do app da plataforma (nada sai do celular). */
data class Oferta(
    val plataforma: String,
    val valor: Double,
    val kmEmbarque: Double?,
    val minEmbarque: Int?,
    val kmViagem: Double,
    val minViagem: Int?,
) {
    val kmTotal: Double get() = kmViagem + (kmEmbarque ?: 0.0)
    val minTotal: Int? get() = if (minViagem == null && minEmbarque == null) null else (minViagem ?: 0) + (minEmbarque ?: 0)

    /** Para usar as mesmas contas do extrato (sinal, sobra). */
    fun comoCorrida(agoraIso: String = "1970-01-01T00:00:00Z") =
        Corrida("oferta", agoraIso, plataforma, valor, kmViagem, kmEmbarque ?: 0.0, minTotal, "tela")
}

/** O que a bolha mostra: o sinal e a conta por trás dele. */
data class AvaliacaoOferta(
    val sinal: Sinal,
    val recebidoPorKm: Double?,
    /** Valor menos o custo do veículo pelos km (corrida + embarque); null sem custo configurado. */
    val sobra: Double?,
    val sobraPorHora: Double?,
)

/**
 * Lê a oferta a partir dos textos da tela, na ordem em que aparecem. Cada
 * plataforma escreve de um jeito ("4 min (1,2 km) de distância", "2,1 km até o
 * passageiro", "Viagem de 15 min (6,3 km)"), então a leitura procura pistas
 * de embarque e de viagem em cada pedaço. Telas que não são de oferta (corrida
 * concluída, ganhos, promoções) não viram oferta.
 */
object LeitorOfertas {
    private val PISTAS_OFERTA = listOf("aceitar", "aceite", "nova viagem", "nova corrida", "nova entrega", "solicitacao", "novo pedido", "pedido de", "recusar", "accept")
    private val PISTAS_FORA = listOf("concluida", "finalizada", "avalie", "como foi a viagem", "seus ganhos", "resumo da semana", "bonus", "promocao")
    private val PISTAS_EMBARQUE = listOf("embarque", "distancia", "ate o passageiro", "ate o cliente", "ate a coleta", "ate voce", "de voce", "coleta", "buscar", "away", "pickup", "ate o restaurante", "ate a loja")
    private val PISTAS_VIAGEM = listOf("viagem", "corrida", "entrega", "destino", "trip", "percurso", "ate o destino")

    // "R$ 1,96/km" e "R$ 30/h" são estimativas da própria plataforma, não o valor da corrida
    private val DINHEIRO = Regex("""(\+?)\s*R\$\s*(\d{1,3}(?:\.\d{3})*(?:,\d{1,2})?|\d+(?:,\d{1,2})?)(?!\d)(\s*(?:/\s*(?:km|h)|por\s+(?:km|hora)))?""", RegexOption.IGNORE_CASE)
    private val KM = Regex("""(\d+(?:[.,]\d+)?)\s*(km|m)\b""", RegexOption.IGNORE_CASE)
    private val HORAS_MIN = Regex("""(\d+)\s*h(?:oras?)?\s*(?:e\s*)?(\d+)\s*min""", RegexOption.IGNORE_CASE)
    private val MIN = Regex("""(\d+)\s*min""", RegexOption.IGNORE_CASE)

    fun sem(t: String): String = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    fun ler(plataforma: String, textos: List<String>): Oferta? {
        val limpos = textos.map { it.trim() }.filter { it.isNotEmpty() }
        if (limpos.isEmpty()) return null
        val tudo = sem(limpos.joinToString(" · "))
        if (PISTAS_OFERTA.none { it in tudo } || PISTAS_FORA.any { it in tudo }) return null

        val valor = limpos.asSequence()
            .flatMap { DINHEIRO.findAll(it) }
            .firstOrNull { it.groupValues[1].isEmpty() && it.groupValues[3].isEmpty() } // "+R$ 2,00" é adicional e "R$ 1,96/km" é estimativa
            ?.groupValues?.get(2)?.replace(".", "")?.replace(',', '.')?.toDoubleOrNull()
            ?.takeIf { it in 1.0..5000.0 } ?: return null

        data class Trecho(val km: Double?, val min: Int?, val tipo: Char) // 'e' embarque, 'v' viagem, '?' sem pista
        val trechos = limpos.mapNotNull { t ->
            val km = KM.find(t)?.let { m ->
                val n = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let null
                if (m.groupValues[2].lowercase() == "m") n / 1000.0 else n
            }
            val min = HORAS_MIN.find(t)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
                ?: MIN.find(t)?.groupValues?.get(1)?.toIntOrNull()
            if (km == null && min == null) return@mapNotNull null
            val s = sem(t)
            val tipo = when {
                PISTAS_EMBARQUE.any { it in s } -> 'e'
                PISTAS_VIAGEM.any { it in s } -> 'v'
                else -> '?'
            }
            Trecho(km, min, tipo)
        }
        var emb = trechos.firstOrNull { it.tipo == 'e' && it.km != null }
        var via = trechos.firstOrNull { it.tipo == 'v' && it.km != null }
        val soltos = trechos.filter { it.tipo == '?' && it.km != null }
        // sem pista: as plataformas mostram o embarque antes da viagem
        if (via == null && emb == null && soltos.size >= 2) { emb = soltos[0]; via = soltos[1] }
        if (via == null) via = soltos.firstOrNull { it !== emb }
        val kmViagem = via?.km ?: return null
        if (kmViagem <= 0 || kmViagem > 500) return null
        return Oferta(plataforma, valor, emb?.km, emb?.min, kmViagem, via.min)
    }

    /**
     * Telas que só aparecem depois de aceitar: indo buscar o passageiro ou o
     * pedido. Só pistas de "indo buscar"; as genéricas ("a caminho", "cheguei",
     * "iniciar viagem", "destino de") também aparecem durante a corrida atual.
     */
    private val PISTAS_ACEITA = listOf(
        "encontro com", "a caminho do passageiro", "a caminho da coleta", "a caminho do restaurante", "buscar passageiro",
        "aguardando passageiro", "aguardando o passageiro",
        "coletar pedido", "retirar pedido", "ir para a coleta", "pedido aceito", "corrida aceita", "viagem aceita",
    )

    /** É a tela de depois de aceitar (e não outra oferta)? */
    fun telaDeAceite(textos: List<String>): Boolean {
        val tudo = sem(textos.joinToString(" · "))
        if (PISTAS_OFERTA.any { it in tudo && it != "pedido de" }) return false
        return PISTAS_ACEITA.any { it in tudo }
    }

    /** Oferta aceita vira corrida "a conferir": a pessoa confirma antes de entrar no extrato. */
    fun comoDetectada(o: Oferta, pacote: String, emIso: String, id: String): Detectada =
        Detectada(
            id = id, pacote = pacote, plataforma = o.plataforma, em = emIso, valor = o.valor, km = o.kmViagem, minutos = o.minTotal,
            trecho = "Oferta aceita na tela · " + listOfNotNull(
                "R$ " + "%.2f".format(java.util.Locale.forLanguageTag("pt-BR"), o.valor),
                "%.1f km".format(java.util.Locale.forLanguageTag("pt-BR"), o.kmTotal),
                o.minTotal?.let { "$it min" },
            ).joinToString(" · "),
            embarqueKm = o.kmEmbarque, origem = "tela",
        )

    fun avaliar(o: Oferta, custoKm: Double?, minimoPorKm: Double): AvaliacaoOferta {
        val c = o.comoCorrida()
        val sobra = custoKm?.let { Extrato.sobra(c, it) }
        return AvaliacaoOferta(
            sinal = Extrato.sinal(c, minimoPorKm),
            recebidoPorKm = Extrato.recebidoPorKm(c),
            sobra = sobra,
            sobraPorHora = sobra?.let { s -> o.minTotal?.takeIf { it > 0 }?.let { s / (it / 60.0) } },
        )
    }
}

/**
 * Decide se a oferta vista foi aceita, tela a tela. Conta como aceite só a
 * tela de "indo buscar" que *aparece* depois da oferta (passa de não para
 * sim em até [janelaMs]). Se ela já estava aberta antes da oferta (oferta em
 * sequência, a caminho do embarque atual), voltar para ela é só recusar.
 * Mesmo assim é palpite: a corrida vai para "a conferir", nunca direto.
 */
class AceiteDeOferta(private val janelaMs: Long = 60_000) {
    private var oferta: Oferta? = null
    private var vistaEm = 0L
    /** Última tela de cada plataforma era a de "indo buscar"? */
    private val aceiteNaTela = mutableMapOf<String, Boolean>()
    /** Estado da tela de aceite que vale comparar (antes da oferta, depois a última depois dela). */
    private var anterior = false

    /**
     * Uma leitura da tela da [plataforma]: a oferta lida (ou null) e se é a
     * tela de "indo buscar". Devolve a oferta quando ela acabou de ser aceita.
     */
    fun ler(plataforma: String, lida: Oferta?, telaDeAceite: Boolean, agoraMs: Long): Oferta? {
        if (lida != null) {
            val pendente = oferta
            // a primeira leitura da oferta guarda como a tela estava antes dela
            if (pendente == null || pendente.plataforma != lida.plataforma || agoraMs - vistaEm >= janelaMs) {
                anterior = aceiteNaTela[plataforma] ?: false
            }
            oferta = lida
            vistaEm = agoraMs
            return null
        }
        aceiteNaTela[plataforma] = telaDeAceite
        val vista = oferta ?: return null
        if (agoraMs - vistaEm >= janelaMs) { oferta = null; return null }
        if (vista.plataforma != plataforma) return null // tela de outro app não diz nada desta oferta
        val antes = anterior
        anterior = telaDeAceite
        if (telaDeAceite && !antes) {
            oferta = null
            return vista
        }
        return null
    }
}
