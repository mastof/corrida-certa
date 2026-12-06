package app.corridacerta.dados

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Texto de um print, no próprio celular (ML Kit com o modelo embutido: a
 * imagem não sai do aparelho). As telas de ganhos põem a hora à esquerda e o
 * valor à direita, e o leitor devolve os dois como pedaços separados; aqui eles
 * são juntados de novo em linhas, de cima para baixo.
 */
object LerPrint {
    data class Pedaco(val texto: String, val topo: Int, val base: Int, val esquerda: Int)

    suspend fun linhas(contexto: Context, imagem: Uri): List<String> {
        val entrada = InputImage.fromFilePath(contexto, imagem)
        val leitor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val resultado = suspendCancellableCoroutine { cont ->
                leitor.process(entrada)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            val pedacos = resultado.textBlocks.flatMap { b -> b.lines }.mapNotNull { l ->
                val r = l.boundingBox ?: return@mapNotNull null
                Pedaco(l.text, r.top, r.bottom, r.left)
            }
            return emLinhas(pedacos)
        } finally {
            leitor.close()
        }
    }

    /** Pedaços cuja altura se sobrepõe em mais da metade estão na mesma linha. */
    fun emLinhas(pedacos: List<Pedaco>): List<String> {
        val linhas = mutableListOf<MutableList<Pedaco>>()
        for (p in pedacos.sortedBy { it.topo }) {
            val alvo = linhas.lastOrNull()?.takeIf { linha ->
                val topo = linha.minOf { it.topo }
                val base = linha.maxOf { it.base }
                val sobre = minOf(base, p.base) - maxOf(topo, p.topo)
                sobre > (p.base - p.topo) / 2
            }
            if (alvo != null) alvo += p else linhas += mutableListOf(p)
        }
        return linhas.map { l -> l.sortedBy { it.esquerda }.joinToString(" ") { it.texto } }
    }
}
