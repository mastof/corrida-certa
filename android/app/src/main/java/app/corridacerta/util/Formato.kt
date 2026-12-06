package app.corridacerta.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val ptBR: Locale = Locale.forLanguageTag("pt-BR")
private val simbolos = DecimalFormatSymbols(ptBR)

/** Preço como na bomba, sempre 3 casas: 6099 → "6,099". */
fun precoBomba(milesimos: Int): String =
    DecimalFormat("0.000", simbolos).format(BigDecimal(milesimos).movePointLeft(3))

/** Dinheiro com 2 casas: 11.14 → "R$ 11,14"; negativo com o sinal antes: "-R$ 12,50". */
fun reais(valor: Double): String {
    val arred = BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP)
    val texto = "R$\u00A0" + DecimalFormat("#,##0.00", simbolos).format(arred.abs())
    return if (arred.signum() < 0) "-$texto" else texto
}

/** Dinheiro arredondado ao real: 25.99 → "R$ 26"; negativo "-R$ 26". */
fun reaisInteiros(valor: Double): String {
    val arred = BigDecimal.valueOf(valor).setScale(0, RoundingMode.HALF_UP)
    val texto = "R$\u00A0" + DecimalFormat("#,##0", simbolos).format(arred.abs())
    return if (arred.signum() < 0) "-$texto" else texto
}

/** Número inteiro com milhar: 1234 → "1.234". */
fun inteiro(n: Long): String = DecimalFormat("#,##0", simbolos).format(n)

/** Peso do voto: 1.5 → "1,5×", 2.0 → "2×". */
fun pesoVoto(peso: Double): String = DecimalFormat("0.#", simbolos).format(peso) + "×"

/** Nível vindo do backend → texto da tela. */
fun nomeDoNivel(nivel: String): String = when (nivel) {
    "suspeito" -> "Suspeito"
    "novato" -> "Novato"
    "colaborador" -> "Colaborador"
    "confiavel" -> "Confiável"
    else -> "Motorista"
}

/** Nível mostrado para os outros: "Suspeito" é só para a própria pessoa saber. */
fun nivelPublico(nivel: String): String = if (nivel == "suspeito") "Novato" else nomeDoNivel(nivel)

/** 1 → "1 ponto", 0/2/−3 → "0 pontos": concordância com o número. */
fun plural(n: Int, singular: String, plural: String): String =
    "$n " + if (n == 1 || n == -1) singular else plural
