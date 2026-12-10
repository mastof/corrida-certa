package app.corridacerta.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos

/** Um bloco da explicação: título curto + texto e, se tiver, um link (rótulo, endereço). */
data class TopicoInfo(val titulo: String, val texto: String, val link: Pair<String, String>? = null)

/**
 * Botão "i" da moldura: abre uma explicação curta da tela (o que é, de onde
 * vêm os números, o que fazer). Toque fora ou "Entendi" fecha.
 */
@Composable
fun BotaoInfo(titulo: String, topicos: List<TopicoInfo>, modifier: Modifier = Modifier) {
    val c = Corrida.cores
    var aberto by remember { mutableStateOf(false) }
    Box(
        modifier.size(Espaco.alvo).clickable(role = Role.Button, onClickLabel = "Como funciona esta tela") { aberto = true },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).border(1.5.dp, c.linhaForte, Raio.pilula), contentAlignment = Alignment.Center) {
            Icone(Icones.info, c.tinta, tamanho = 20.dp, descricao = "Como funciona: $titulo")
        }
    }
    if (aberto) {
        Dialog(onDismissRequest = { aberto = false }) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 560.dp).background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e3),
                verticalArrangement = Arrangement.spacedBy(Espaco.e2),
            ) {
                Sobrelinha("Como funciona")
                BasicText(titulo, style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t3), modifier = Modifier.semantics { heading() })
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                    topicos.forEach { t ->
                        Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                            BasicText(t.titulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                            BasicText(t.texto, style = Tipos.corpo.copy(color = c.tinta2))
                            t.link?.let { (rotulo, endereco) ->
                                val uri = androidx.compose.ui.platform.LocalUriHandler.current
                                BasicText(
                                    rotulo,
                                    style = Tipos.corpo.copy(color = c.tinta, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
                                    modifier = Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClickLabel = "Abrir no navegador") { runCatching { uri.openUri(endereco) } }.padding(vertical = Espaco.meio),
                                )
                            }
                        }
                    }
                }
                BotaoAcao("Entendi", { aberto = false })
            }
        }
    }
}
