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
 * Teclado da bomba: até 4 dígitos, sempre com 3 casas (R$ x,xxx).
 * `tecla` é "0".."9", "apagar" ou "limpar".
 */
object TecladoPreco {
    const val DIGITOS = 4

    fun teclar(atual: String, tecla: String): String = when (tecla) {
        "apagar" -> atual.dropLast(1)
        "limpar" -> ""
        else -> if (tecla.length == 1 && tecla[0].isDigit() && atual.length < DIGITOS) atual + tecla else atual
    }

    /** "60" → "6,0__" (o visor mostra o que falta). */
    fun visor(digitos: String): String {
        val d = digitos.padEnd(DIGITOS, '_')
        return "${d[0]},${d.substring(1)}"
    }

    /** "6099" → 6.099; incompleto → null. */
    fun valor(digitos: String): Double? = if (digitos.length == DIGITOS) digitos.toInt() / 1000.0 else null
}
