package app.corridacerta

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.corridacerta.ui.tema.CoresClaro
import app.corridacerta.ui.tema.CoresEscuro
import app.corridacerta.ui.tema.CorridaCores
import app.corridacerta.ui.tema.Sinal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.roundToInt

/**
 * Garante que o tema do app é o mesmo de design/tokens.css (a fonte de verdade).
 * Se alguém mudar uma cor em um lugar só, este teste quebra.
 */
class TokensTest {
    private val css: String = run {
        val arquivo = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "design/tokens.css") }
            .firstOrNull { it.exists() }
            ?: error("design/tokens.css não encontrado subindo a partir de ${File("").absolutePath}")
        arquivo.readText()
    }

    private fun bloco(seletor: String): Map<String, String> {
        val inicio = css.indexOf(seletor).also { assertTrue("seletor $seletor", it >= 0) }
        val abre = css.indexOf('{', inicio)
        val fecha = css.indexOf('}', abre)
        return Regex("""--([a-z0-9-]+)\s*:\s*([^;]+);""")
            .findAll(css.substring(abre + 1, fecha))
            .associate { it.groupValues[1] to it.groupValues[2].trim() }
    }

    /** Converte "#rrggbb" ou "rgba(r, g, b, a)" em ARGB. Outros valores (color-mix) são ignorados. */
    private fun argb(valor: String): Int? {
        Regex("""^#([0-9a-fA-F]{6})$""").find(valor)?.let { return (0xFF000000 or it.groupValues[1].toLong(16)).toInt() }
        Regex("""^rgba\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*([\d.]+)\s*\)$""").find(valor)?.let {
            val (r, g, b, a) = it.destructured
            return Color(r.toInt(), g.toInt(), b.toInt(), (a.toFloat() * 255).roundToInt()).toArgb()
        }
        return null
    }

    private fun conferir(nomeTema: String, tokens: Map<String, String>, cores: CorridaCores) {
        val mapa = mapOf(
            "fundo" to cores.fundo, "superficie" to cores.superficie, "rebaixo" to cores.rebaixo,
            "tinta" to cores.tinta, "tinta-2" to cores.tinta2, "tinta-3" to cores.tinta3,
            "linha" to cores.linha, "linha-forte" to cores.linhaForte,
            "acao" to cores.acao, "acao-texto" to cores.acaoTexto, "acao-borda" to cores.acaoBorda, "acao-tinta" to cores.acaoTinta,
            "ok" to cores.ok, "alerta" to cores.alerta, "erro" to cores.erro, "info" to cores.info, "foco" to cores.foco,
        )
        for ((nome, cor) in mapa) {
            val valor = tokens[nome] ?: error("$nomeTema: token --$nome não está no tokens.css")
            val esperado = argb(valor) ?: error("$nomeTema: --$nome tem valor que o teste não entende: $valor")
            assertEquals("$nomeTema: --$nome", Integer.toHexString(esperado), Integer.toHexString(cor.toArgb()))
        }
    }

    @Test
    fun `tema claro igual ao tokens css`() = conferir("claro", bloco("[data-tema=\"claro\"]"), CoresClaro)

    @Test
    fun `tema escuro igual ao tokens css`() = conferir("escuro", bloco("[data-tema=\"escuro\"] {"), CoresEscuro)

    @Test
    fun `semáforo igual ao tokens css`() {
        // os --sinal-* só existem uma vez no arquivo, então basta procurar no texto todo
        fun token(nome: String) = argb(
            Regex("""--$nome\s*:\s*([^;]+);""").find(css)?.groupValues?.get(1)?.trim()
                ?: error("token --$nome não está no tokens.css"),
        )
        assertEquals(token("sinal-compensa"), Sinal.compensa.toArgb())
        assertEquals(token("sinal-compensa-texto"), Sinal.compensaTexto.toArgb())
        assertEquals(token("sinal-avaliar"), Sinal.avaliar.toArgb())
        assertEquals(token("sinal-avaliar-texto"), Sinal.avaliarTexto.toArgb())
        assertEquals(token("sinal-nao"), Sinal.nao.toArgb())
        assertEquals(token("sinal-nao-texto"), Sinal.naoTexto.toArgb())
    }
}
