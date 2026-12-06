package app.corridacerta.ui.tema

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.corridacerta.R

/** Largura da Archivo (eixo wdth): estreita, como placa e visor de bomba. */
private const val LARGURA_DISPLAY = 72f

@OptIn(ExperimentalTextApi::class)
private fun archivo(peso: Int) = Font(
    R.font.archivo,
    weight = FontWeight(peso),
    variationSettings = FontVariation.Settings(FontVariation.weight(peso), FontVariation.width(LARGURA_DISPLAY)),
)

@OptIn(ExperimentalTextApi::class)
private fun publicSans(peso: Int) = Font(
    R.font.public_sans,
    weight = FontWeight(peso),
    variationSettings = FontVariation.Settings(FontVariation.weight(peso)),
)

val Archivo = FontFamily(archivo(700), archivo(800))
val PublicSans = FontFamily(publicSans(400), publicSans(500), publicSans(600), publicSans(700))

/** Escala 1,25 a partir de 16 (DESIGN.md, parte 3). */
object Escala {
    val rotulo = 13.sp
    val corpo = 16.sp
    val t1 = 20.sp
    val t2 = 25.sp
    val t3 = 31.sp
    val t4 = 39.sp
    val t5 = 49.sp
    val t6 = 61.sp
    val t7 = 76.sp
}

private val semFolga = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)

object Tipos {
    val corpo = TextStyle(fontFamily = PublicSans, fontWeight = FontWeight.Normal, fontSize = Escala.corpo, lineHeight = 1.5.em)

    val display = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.ExtraBold,
        fontSize = Escala.t4,
        lineHeight = 1.1.em,
        letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
        lineHeightStyle = semFolga,
    )

    val numero = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.02).em,
        fontFeatureSettings = "tnum",
        lineHeightStyle = semFolga,
    )

    val rotulo = TextStyle(
        fontFamily = PublicSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = Escala.rotulo,
        letterSpacing = 0.06.em,
    )
}
