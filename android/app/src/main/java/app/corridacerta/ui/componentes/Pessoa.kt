package app.corridacerta.ui.componentes

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Tipos
import java.util.Locale

/** Fotos já baixadas nesta sessão do app (chave = caminho com versão). */
private object CacheDeFotos {
    private val mapa = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 60
    }
    @Synchronized fun ler(c: String) = mapa[c]
    @Synchronized fun guardar(c: String, b: ImageBitmap) { mapa[c] = b }
}

/** "Ana Lima" → "AL"; sem nome → null. */
fun iniciais(nome: String?): String? =
    nome?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }?.let { partes ->
        (partes.first().take(1) + (if (partes.size > 1) partes.last().take(1) else "")).uppercase(Locale.forLanguageTag("pt-BR"))
    }?.takeIf { it.isNotEmpty() }

/**
 * Foto redonda da pessoa. Sem foto: iniciais (ou o ícone de pessoa, sem nome).
 * `destaque` usa a moldura de faixa (perfil da própria pessoa).
 */
@Composable
fun Avatar(
    caminhoFoto: String?,
    nome: String?,
    tamanho: Dp,
    baixar: suspend (String) -> ByteArray,
    modifier: Modifier = Modifier,
    destaque: Boolean = false,
) {
    val c = Corrida.cores
    var foto by remember(caminhoFoto) { mutableStateOf(caminhoFoto?.let(CacheDeFotos::ler)) }
    LaunchedEffect(caminhoFoto) {
        if (caminhoFoto != null && foto == null) {
            foto = runCatching {
                val bytes = baixar(caminhoFoto)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also { CacheDeFotos.guardar(caminhoFoto, it) }
            }.getOrNull()
        }
    }
    val borda = if (destaque) c.acaoBorda else c.linhaForte
    Box(
        modifier
            .size(tamanho)
            .clip(CircleShape)
            .background(if (destaque) c.acao.copy(alpha = if (c.escuro) 0.16f else 0.22f) else c.rebaixo)
            .border(if (destaque) 2.dp else 1.dp, borda, CircleShape)
            .semantics { contentDescription = if (nome != null) "Foto de $nome" else "Foto do perfil" },
        contentAlignment = Alignment.Center,
    ) {
        val f = foto
        when {
            f != null -> Image(f, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(tamanho))
            iniciais(nome) != null -> BasicText(
                iniciais(nome)!!,
                style = Tipos.display.copy(color = c.tinta, fontSize = (tamanho.value * 0.36f).sp, letterSpacing = Tipos.corpo.letterSpacing),
            )
            else -> Icone(Icones.perfil, c.tinta2, tamanho = tamanho * 0.45f)
        }
    }
}

private const val CAMINHO_ESTRELA =
    "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z"

private fun estrela(cheia: Boolean) = ImageVector.Builder(if (cheia) "estrela_cheia" else "estrela", 24.dp, 24.dp, 24f, 24f).apply {
    addPath(
        pathData = addPathNodes(CAMINHO_ESTRELA),
        fill = if (cheia) SolidColor(Color.Black) else null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineJoin = StrokeJoin.Round,
    )
}.build()

object Estrela {
    val cheia = estrela(true)
    val vazia = estrela(false)
}

/** Estrelas em tinta (cheia) e tinta 3 (vazia). Nunca amarelas: amarelo é só clique. */
@Composable
fun Estrelas(nota: Double, modifier: Modifier = Modifier, tamanho: Dp = 20.dp) {
    val c = Corrida.cores
    // meia estrela arredonda para cima (4,5 → 5), como se lê; o leitor de tela diz a média de verdade
    val cheias = kotlin.math.floor(nota + 0.5).toInt().coerceIn(0, 5)
    val media = java.text.DecimalFormat("0.#", java.text.DecimalFormatSymbols(java.util.Locale.forLanguageTag("pt-BR"))).format(nota)
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = "$media de 5 estrelas" },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(5) { i -> Icone(if (i < cheias) Estrela.cheia else Estrela.vazia, if (i < cheias) c.tinta else c.tinta3, tamanho = tamanho) }
    }
}

/** Linha de autor: nome (ou "Motorista") + nível + quando. */
@Composable
fun LinhaAutor(nome: String?, nivel: String, quando: String, extra: String? = null) {
    val c = Corrida.cores
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        BasicText(nome ?: "Motorista", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
        BasicText(
            listOfNotNull(nivel, quando, extra).joinToString(" · "),
            style = Tipos.rotulo.copy(color = c.tinta2, letterSpacing = Tipos.corpo.letterSpacing, fontWeight = FontWeight.Normal),
        )
    }
}
