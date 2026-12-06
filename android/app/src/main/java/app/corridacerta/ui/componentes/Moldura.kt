package app.corridacerta.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Tipos

/** Traço de faixa amarelo + texto curto em maiúsculas (DESIGN.md 6.1). */
@Composable
fun Sobrelinha(texto: String, modifier: Modifier = Modifier) {
    val c = Corrida.cores
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        Box(
            Modifier.size(24.dp, 4.dp)
                .border(1.dp, c.acaoBorda, RoundedCornerShape(2.dp))
                .background(c.acao, RoundedCornerShape(2.dp)),
        )
        BasicText(
            texto.uppercase(),
            style = Tipos.rotulo.copy(color = c.acaoTinta, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em),
        )
    }
}

/**
 * Moldura igual em toda tela: sobrelinha, título com ponto final na cor de ação,
 * uma linha de subtítulo e controles à direita.
 */
@Composable
fun Moldura(
    sobrelinha: String,
    titulo: String,
    subtitulo: String,
    modifier: Modifier = Modifier,
    /** Sinal amarelo do fim do título: "." (padrão) ou "?" quando o título é pergunta. */
    fim: String = ".",
    controles: @Composable RowScope.() -> Unit = {},
) {
    val c = Corrida.cores
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        Sobrelinha(sobrelinha)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
            BasicText(
                buildAnnotatedString {
                    append(titulo)
                    withStyle(SpanStyle(color = c.acaoTinta)) { append(fim) }
                },
                style = Tipos.display.copy(color = c.tinta),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            controles()
        }
        if (subtitulo.isNotEmpty()) BasicText(subtitulo, style = Tipos.corpo.copy(color = c.tinta2))
    }
}
