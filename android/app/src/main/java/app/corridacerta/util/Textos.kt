package app.corridacerta.util

import java.util.Locale

private val ptBR: Locale = Locale.forLanguageTag("pt-BR")
private val minusculas = setOf("de", "da", "do", "das", "dos", "e", "a", "o")
private val sufixos = Regex("""(\s*[-–]?\s*\b(LTDA|LIMITADA|EIRELI|ME|EPP|S/?A|S\.A\.?|SOCIEDADE ANONIMA)\b\.?)+\s*$""", RegexOption.IGNORE_CASE)
private val siglas = setOf("BR", "GNV", "ALE", "SP", "RJ", "MG")

/** "CENTRO AUTOMOTIVO DINAMITE LTDA" → "Centro Automotivo Dinamite". */
fun nomeDoPosto(nome: String): String {
    val limpo = nome.trim().replace(Regex("""[\s.,;-]+$"""), "")
    val semSufixo = limpo.replace(sufixos, "").trim().trimEnd('.', ',', '-').trim().ifEmpty { limpo }
    if (semSufixo.any { it.isLowerCase() }) return semSufixo // já veio bem escrito (OSM)
    return semSufixo.lowercase(ptBR).split(Regex("\\s+")).mapIndexed { i, p ->
        when {
            p.uppercase(ptBR) in siglas -> p.uppercase(ptBR)
            i > 0 && p in minusculas -> p
            else -> p.replaceFirstChar { it.titlecase(ptBR) }
        }
    }.joinToString(" ")
}

/** "IPIRANGA" → "Ipiranga"; "BANDEIRA BRANCA" → "Bandeira branca". */
fun nomeDaBandeira(bandeira: String?): String? =
    bandeira?.trim()?.takeIf { it.isNotEmpty() }?.let { b ->
        if (b.uppercase(ptBR) in siglas) b.uppercase(ptBR)
        else b.lowercase(ptBR).replaceFirstChar { it.titlecase(ptBR) }
    }

/**
 * Teclado da bomba: até 4 dígitos, sempre com 3 casas (R$ x,xxx). Bastam os 2
 * primeiros: o que faltar vira zero ("47" → 4,700; "479" → 4,790).
 * `tecla` é "0".."9", "apagar" ou "limpar".
 */
object TecladoPreco {
    const val DIGITOS = 4
    const val MINIMO = 2

    fun teclar(atual: String, tecla: String): String = when (tecla) {
        "apagar" -> atual.dropLast(1)
        "limpar" -> ""
        else -> if (tecla.length == 1 && tecla[0].isDigit() && atual.length < DIGITOS) atual + tecla else atual
    }

    /** "6" → "6,___"; com 2 dígitos ou mais o que falta já aparece como zero: "47" → "4,700". */
    fun visor(digitos: String): String {
        val d = digitos.padEnd(DIGITOS, if (digitos.length >= MINIMO) '0' else '_')
        return "${d[0]},${d.substring(1)}"
    }

    /** Milésimos de real: "479" → 4790; menos de 2 dígitos → null. */
    fun milesimos(digitos: String): Int? = if (digitos.length >= MINIMO) digitos.padEnd(DIGITOS, '0').toInt() else null

    /** "6099" → 6.099; "47" → 4.7; menos de 2 dígitos → null. */
    fun valor(digitos: String): Double? = milesimos(digitos)?.let { it / 1000.0 }
}
