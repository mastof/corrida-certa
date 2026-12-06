package app.corridacerta.ui.componentes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos

/** O único bloco amarelo da tela (DESIGN.md 6.4). Texto diz o que acontece. */
@Composable
fun BotaoAcao(texto: String, aoTocar: () -> Unit, modifier: Modifier = Modifier) {
    val c = Corrida.cores
    val interacao = remember { MutableInteractionSource() }
    val pressionado by interacao.collectIsPressedAsState()
    val escala by animateFloatAsState(if (pressionado) 0.98f else 1f, tween(120), label = "toque")
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = Espaco.alvoCta)
            .scale(escala)
            .clip(Raio.controle)
            .background(c.acao)
            .border(1.5.dp, c.acaoBorda, Raio.controle)
            .clickable(interactionSource = interacao, indication = null, role = Role.Button, onClick = aoTocar),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(texto, style = Tipos.corpo.copy(color = c.acaoTexto, fontWeight = FontWeight.Bold))
    }
}

/**
 * Botão secundário: superfície com borda forte. Desligado (enabled = false):
 * texto em tinta 3, sem toque, e o leitor de tela anuncia "desativado".
 */
@Composable
fun BotaoLinha(texto: String, aoTocar: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Corrida.cores
    Box(
        modifier
            .heightIn(min = Espaco.alvoCta)
            .clip(Raio.controle)
            .background(c.superficie)
            .border(1.dp, if (enabled) c.linhaForte else c.linha, Raio.controle)
            .clickable(enabled = enabled, role = Role.Button, onClick = aoTocar),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(texto, style = Tipos.corpo.copy(color = if (enabled) c.tinta else c.tinta3, fontWeight = FontWeight.SemiBold))
    }
}
