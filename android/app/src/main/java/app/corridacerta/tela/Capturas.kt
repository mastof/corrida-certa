package app.corridacerta.tela

import android.content.Context
import androidx.core.content.edit
import app.corridacerta.dados.Captura
import app.corridacerta.dados.TelaCapturada
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Onde as telas capturadas ficam: um arquivo no armazenamento do app (não
 * vai para backup nem para a internet). Guarda as últimas 400.
 */
object Capturas {
    private const val ARQUIVO = "capturas.jsonl"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private var ultima: List<String>? = null

    private fun prefs(c: Context) = c.getSharedPreferences("leitor_tela", Context.MODE_PRIVATE)
    /** Desligada por padrão; na versão de teste vem ligada (a pessoa pode desligar). */
    fun ligada(c: Context): Boolean = prefs(c).getBoolean("captura", app.corridacerta.util.ModoTeste.versaoDeTeste)
    fun ligar(c: Context, ligada: Boolean) { prefs(c).edit { putBoolean("captura", ligada) } }

    private fun arquivo(c: Context) = File(c.filesDir, ARQUIVO)

    fun guardar(c: Context, tela: TelaCapturada) {
        if (tela.textos == ultima) return // a mesma tela várias vezes seguidas: guarda uma
        ultima = tela.textos
        val f = arquivo(c)
        f.appendText(json.encodeToString(TelaCapturada.serializer(), tela) + "\n")
        // de vez em quando corta o começo para ficar nas últimas MAXIMO
        val linhas = f.readLines()
        if (linhas.size > Captura.MAXIMO + 80) f.writeText(linhas.takeLast(Captura.MAXIMO).joinToString("\n", postfix = "\n"))
    }

    fun ler(c: Context): List<TelaCapturada> =
        arquivo(c).takeIf { it.exists() }?.readLines().orEmpty()
            .mapNotNull { runCatching { json.decodeFromString(TelaCapturada.serializer(), it) }.getOrNull() }

    fun quantas(c: Context): Int = arquivo(c).takeIf { it.exists() }?.useLines { s -> s.count { it.isNotBlank() } } ?: 0

    fun apagar(c: Context) {
        arquivo(c).delete()
        ultima = null
    }
}
