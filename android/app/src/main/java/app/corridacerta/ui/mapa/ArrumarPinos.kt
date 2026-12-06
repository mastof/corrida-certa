package app.corridacerta.ui.mapa

/*
 * Sem agrupar: cada posto continua com seu lugar no mapa. Para os pinos não se
 * taparem, cada um ganha o desenho completo só se couber sem cobrir um pino já
 * colocado; senão vira uma bolinha no lugar exato (ainda tocável). A ordem de
 * quem escolhe primeiro: o mais barato, depois os com preço do menor para o
 * maior, por fim os sem preço. Aproximar o mapa abre espaço e as bolinhas
 * voltam a ser pinos.
 */

enum class FormaPino { Completo, Bolinha }

/** Um posto já projetado na tela (px). */
data class CandidatoPino(val id: Int, val x: Float, val y: Float, val preco: Int?, val barato: Boolean)

/** Tamanho (px) do desenho completo: com preço e sem preço. A ponta fica embaixo, no centro. */
data class TamanhoPino(val larguraPreco: Float, val alturaPreco: Float, val larguraSem: Float, val alturaSem: Float, val folga: Float)

data class PinoArrumado(val candidato: CandidatoPino, val forma: FormaPino)

private class Caixa(val esq: Float, val topo: Float, val dir: Float, val base: Float) {
    fun cruza(o: Caixa) = esq < o.dir && o.esq < dir && topo < o.base && o.topo < base
}

/**
 * Decide a forma de cada pino e devolve na ordem de desenho: bolinhas por baixo,
 * depois os pinos completos do mais caro ao mais barato (o mais barato por cima).
 */
fun arrumarPinos(candidatos: List<CandidatoPino>, t: TamanhoPino): List<PinoArrumado> {
    val prioridade = candidatos.sortedWith(
        compareByDescending<CandidatoPino> { it.barato }
            .thenBy { it.preco == null }
            .thenBy { it.preco ?: Int.MAX_VALUE }
            .thenBy { it.id },
    )
    val ocupadas = mutableListOf<Caixa>()
    val escolhidos = prioridade.map { c ->
        val (l, a) = if (c.preco != null) t.larguraPreco to t.alturaPreco else t.larguraSem to t.alturaSem
        val caixa = Caixa(c.x - l / 2 - t.folga, c.y - a - t.folga, c.x + l / 2 + t.folga, c.y + t.folga)
        // o mais barato nunca encolhe
        if (c.barato || ocupadas.none { it.cruza(caixa) }) {
            ocupadas += caixa
            PinoArrumado(c, FormaPino.Completo)
        } else PinoArrumado(c, FormaPino.Bolinha)
    }
    val bolinhas = escolhidos.filter { it.forma == FormaPino.Bolinha }
    val completos = escolhidos.filter { it.forma == FormaPino.Completo }.reversed()
    return bolinhas + completos
}
