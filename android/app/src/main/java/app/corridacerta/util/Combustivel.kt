package app.corridacerta.util

import java.time.Duration
import java.time.Instant

/** Mesmos códigos do backend (backend/src/domain/fuel.ts). */
enum class Combustivel(
    val codigo: String,
    val curto: String,
    val longo: String,
    /** Como aparece no meio de uma frase: minúsculo, mas siglas ficam em maiúsculas. */
    val emFrase: String,
    /** "o" ou "a", para "A gasolina está a…" / "O diesel S10 está a…". */
    val artigo: String,
) {
    Gasolina("GASOLINA", "Gasolina", "GASOLINA", "gasolina", "a"),
    Etanol("ETANOL", "Etanol", "ETANOL", "etanol", "o"),
    Aditivada("GASOLINA_ADITIVADA", "Aditivada", "ADITIVADA", "gasolina aditivada", "a"),
    DieselS10("DIESEL_S10", "Diesel S10", "DIESEL S10", "diesel S10", "o"),
    Diesel("DIESEL", "Diesel", "DIESEL", "diesel", "o"),
    Gnv("GNV", "GNV", "GNV", "GNV", "o");

    /** GNV é vendido por metro cúbico; o resto, por litro. */
    val porUnidade: String get() = if (this == Gnv) "por m³" else "por litro"

    /** "da gasolina", "do etanol": depois de "preço". */
    val deArtigo: String get() = (if (artigo == "a") "da " else "do ") + emFrase

    /** "A gasolina", "O diesel S10": começo de frase. */
    val comArtigo: String get() = "${artigo.uppercase()} $emFrase"

    companion object {
        fun doCodigo(codigo: String): Combustivel? = entries.firstOrNull { it.codigo == codigo }
    }
}

/** De onde veio o preço, como o motorista lê (DESIGN.md: fonte com cor e símbolo fixos). */
enum class Fonte(val nome: String) {
    Motoristas("Motoristas"),
    Google("Google"),
    Anp("ANP");

    companion object {
        fun doCodigo(codigo: String): Fonte = when (codigo) {
            "user" -> Motoristas
            "google" -> Google
            else -> Anp
        }
    }
}

/** "agora", "há 20 min", "há 2 h", "ontem", "há 4 dias". */
fun idade(isoData: String, agora: Instant = Instant.now()): String {
    val quando = runCatching { Instant.parse(isoData) }.getOrNull() ?: return ""
    val min = Duration.between(quando, agora).toMinutes().coerceAtLeast(0)
    return when {
        min < 2 -> "agora"
        min < 60 -> "há $min min"
        min < 24 * 60 -> "há ${min / 60} h"
        min < 48 * 60 -> "ontem"
        else -> "há ${min / (24 * 60)} dias"
    }
}

/** 450 → "450 m"; 1530 → "1,5 km". */
fun distancia(metros: Int): String =
    if (metros < 1000) "$metros\u00A0m" else "%.1f\u00A0km".format(java.util.Locale.forLanguageTag("pt-BR"), metros / 1000.0)
