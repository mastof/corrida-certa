package app.corridacerta.util

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Valor digitado como na maquininha de cartão: a vírgula fica parada e cada
 * dígito entra pela direita. 1 → 0,01; 2 → 0,12; 5 → 1,25. Apagar tira o
 * último dígito.
 */
object Maquininha {
    /** Até R$ 9.999.999,99: mais que isso é engano de digitação. */
    private const val MAX_DIGITOS = 9
    private val pt = DecimalFormatSymbols(Locale.forLanguageTag("pt-BR"))

    /** Dígitos guardados (sem zeros à esquerda) a partir de um valor. */
    fun digitosDe(valor: Double?, casas: Int): String =
        valor?.takeIf { it > 0 }?.let { BigDecimal.valueOf(it).movePointRight(casas).setScale(0, java.math.RoundingMode.HALF_UP).toPlainString() }.orEmpty()

    /** "125" com 2 casas → "1,25"; "" → "" (o campo mostra o 0,00 apagado). */
    fun formatar(digitos: String, casas: Int): String {
        if (digitos.isEmpty()) return ""
        val padrao = if (casas == 0) "#,##0" else "#,##0." + "0".repeat(casas)
        return DecimalFormat(padrao, pt).format(BigDecimal(digitos).movePointLeft(casas))
    }

    fun valor(digitos: String, casas: Int): Double? = digitos.takeIf { it.isNotEmpty() }?.let { BigDecimal(it).movePointLeft(casas).toDouble() }

    /**
     * O que a pessoa fez no campo: tirou um caractere (apaga o último dígito,
     * mesmo que tenha apagado a vírgula ou o ponto) ou digitou (entra pela direita).
     */
    fun mudar(digitosAntes: String, textoAntes: String, textoNovo: String): String {
        val novos = textoNovo.filter(Char::isDigit).trimStart('0')
        val antes = digitosAntes
        val resultado = when {
            textoNovo.length < textoAntes.length && novos.length >= antes.length -> antes.dropLast(1) // apagou vírgula/ponto
            else -> novos
        }
        return resultado.take(MAX_DIGITOS)
    }
}
