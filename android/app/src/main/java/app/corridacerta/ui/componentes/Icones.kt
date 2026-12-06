package app.corridacerta.ui.componentes

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.size

/**
 * Ícones no traço da Lucide (DESIGN.md: uma biblioteca só, traço 2).
 * Desenhados a partir dos caminhos SVG, sem dependência extra.
 */
private fun lucide(nome: String, vararg caminhos: String): ImageVector =
    ImageVector.Builder(nome, 24.dp, 24.dp, 24f, 24f).apply {
        for (d in caminhos) {
            addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private fun circulo(cx: Float, cy: Float, r: Float) =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

object Icones {
    val carro = lucide(
        "carro",
        "M19 17h2c.6 0 1-.4 1-1v-3c0-.9-.7-1.7-1.5-1.9C18.7 10.6 16 10 16 10s-1.3-1.4-2.2-2.3c-.5-.4-1.1-.7-1.8-.7H5c-.6 0-1.1.4-1.4.9l-1.4 2.9A3.7 3.7 0 0 0 2 12v4c0 .6.4 1 1 1h2",
        circulo(7f, 17f, 2f), "M9 17h6", circulo(17f, 17f, 2f),
    )
    val combustivel = lucide(
        "combustivel",
        "M3 22H15", "M4 9H14", "M14 22V4a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v18",
        "M14 13h2a2 2 0 0 1 2 2v2a2 2 0 0 0 2 2a2 2 0 0 0 2-2V9.83a2 2 0 0 0-.59-1.42L18 5",
    )
    val ganhos = lucide("ganhos", "M3 3v16a2 2 0 0 0 2 2h16", "M18 17V9", "M13 17V5", "M8 17v-3")
    val perfil = lucide("perfil", "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2", circulo(12f, 7f, 4f))
    val ok = lucide("ok", "M20 6 9 17l-5-5")
    val navegar = lucide("navegar", "M3 11 22 2 13 21 11 13 3 11Z")
    val voltar = lucide("voltar", "m15 18-6-6 6-6")
    val avancar = lucide("avancar", "m9 18 6-6-6-6")
    val fechar = lucide("fechar", "M18 6 6 18", "m6 6 12 12")
    val lapis = lucide("lapis", "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z")
    val relogio = lucide("relogio", circulo(12f, 12f, 10f), "M12 6v6l4 2")
    val globo = lucide("globo", circulo(12f, 12f, 10f), "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20", "M2 12h20")
    val predio = lucide("predio", "M6 22V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v18Z", "M6 12H4a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h2", "M18 9h2a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-2", "M10 6h4", "M10 10h4", "M10 14h4", "M10 18h4")
    val apagar = lucide("apagar", "M10 5a2 2 0 0 0-1.344.519l-6.328 5.74a1 1 0 0 0 0 1.481l6.328 5.741A2 2 0 0 0 10 19h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2z", "m12 9 6 6", "m18 9-6 6")
    val mira = lucide("mira", "M2 12H5", "M19 12H22", "M12 2V5", "M12 19V22", circulo(12f, 12f, 7f))
    val pino = lucide("pino", "M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0", circulo(12f, 10f, 3f))
    val camera = lucide("camera", "M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z", circulo(12f, 13f, 3f))
    val cadeado = lucide("cadeado", "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z", "M7 11V7a5 5 0 0 1 10 0v4")
    val info = lucide("info", circulo(12f, 12f, 10f), "M12 16v-4", "M12 8h.01")
    val bandeira = lucide("bandeira", "M4 22V4", "M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z")
    val arquivo = lucide("arquivo", "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z", "M14 2v4a2 2 0 0 0 2 2h4")
    val imagem = lucide("imagem", "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", circulo(9f, 9f, 2f), "m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21")
    val semSinal = lucide("sem_sinal", "M12 20h.01", "M8.5 16.43a5 5 0 0 1 7 0", "M2 2l20 20", "M5 12.86a10 10 0 0 1 5.17-2.69", "M19 12.86a10 10 0 0 0-2-1.41", "M2 8.82a15 15 0 0 1 4.17-2.65", "M10.66 5c4.01-.36 8.14.9 11.34 3.76")
}

@Composable
fun Icone(icone: ImageVector, cor: Color, modifier: Modifier = Modifier, tamanho: Dp = 20.dp, descricao: String? = null) {
    Image(
        painter = rememberVectorPainter(icone),
        contentDescription = descricao,
        colorFilter = ColorFilter.tint(cor),
        modifier = modifier.size(tamanho).then(if (descricao == null) Modifier else Modifier.semantics { contentDescription = descricao }),
    )
}
