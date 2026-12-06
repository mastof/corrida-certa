package app.corridacerta.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Tipos

enum class Aba(val rotulo: String, val icone: ImageVector) {
    Corridas("Corridas", Icones.carro),
    Combustivel("Combustível", Icones.combustivel),
    Ganhos("Ganhos", Icones.ganhos),
    Perfil("Perfil", Icones.perfil),
}

/** Aba ativa: traço de faixa amarelo no topo + tinta cheia (não é bloco amarelo). */
@Composable
fun BarraNavegacao(atual: Aba, aoTrocar: (Aba) -> Unit) {
    val c = Corrida.cores
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.superficie)
            // só a linha de cima, como no design (borda nos 4 lados aparecia nas laterais)
            .drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .navigationBarsPadding()
            .height(64.dp),
        // espaço igual entre os itens (com abas de largura igual, "Combustível" ficava colado em "Corridas")
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        for (aba in Aba.entries) {
            val ativa = aba == atual
            val cor = if (ativa) c.tinta else c.tinta2
            Box(
                Modifier
                    .widthIn(min = 48.dp)
                    .height(64.dp)
                    .semantics { selected = ativa }
                    .clickable(role = Role.Tab) { aoTrocar(aba) }
                    .padding(horizontal = Espaco.e1),
                contentAlignment = Alignment.Center,
            ) {
                if (ativa) {
                    Box(
                        Modifier.align(Alignment.TopCenter).size(24.dp, 4.dp)
                            .background(c.acao, RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                    Icone(aba.icone, cor)
                    BasicText(
                        aba.rotulo,
                        style = Tipos.rotulo.copy(
                            color = cor,
                            letterSpacing = Tipos.corpo.letterSpacing,
                            fontWeight = if (ativa) FontWeight.Bold else FontWeight.Medium,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Estado vazio: diz o que vai aparecer e como fazer aparecer, com no máximo uma ação.
 * Nunca "Nenhum dado encontrado".
 */
@Composable
fun EstadoVazio(icone: ImageVector, titulo: String, texto: String, modifier: Modifier = Modifier, acao: (@Composable () -> Unit)? = null) {
    val c = Corrida.cores
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, c.linha, RoundedCornerShape(16.dp))
            .background(c.superficie, RoundedCornerShape(16.dp))
            .padding(Espaco.e3),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        Box(Modifier.size(64.dp).background(c.rebaixo, CircleShape), contentAlignment = Alignment.Center) {
            Icone(icone, c.tinta2, tamanho = 24.dp)
        }
        BasicText(titulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center))
        BasicText(texto, style = Tipos.corpo.copy(color = c.tinta2, textAlign = TextAlign.Center))
        if (acao != null) Box(Modifier.fillMaxWidth().heightIn(min = Espaco.alvo)) { acao() }
    }
}
