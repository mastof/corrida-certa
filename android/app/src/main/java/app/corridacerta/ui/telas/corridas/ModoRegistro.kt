package app.corridacerta.ui.telas.corridas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.tema.Corrida as Tema
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos

private class Modo(val nome: String, val resumo: String, val selos: List<String>, val bom: String, val ruim: String, val pronto: Boolean)

private val MODOS = listOf(
    Modo("À mão", "Você digita valor, km e minutos (ou A e B, sem app)", listOf("sem permissão", "funciona com tudo", "corrida particular"),
        "Funciona com qualquer plataforma, sem dar permissão nenhuma.", "Leva uns segundos por corrida.", pronto = true),
    Modo("Sinal pela tela", "Lê a oferta no app da plataforma e mostra se compensa", listOf("automático", "beta", "Pro"),
        "Avisa se compensa antes de você aceitar e, se aceitar no app da plataforma, a corrida fica em \"a conferir\" para você confirmar.",
        "Precisa da permissão de acessibilidade e pode falhar quando o app da plataforma muda.", pronto = true),
    Modo("Pelas notificações", "Pega o valor do aviso de corrida concluída", listOf("automático", "permissão leve", "Pro"),
        "Mais simples: só lê os avisos das plataformas que você marcar, e você confere antes de entrar no extrato.",
        "Só funciona se a plataforma mandar aviso com o valor; o km costuma faltar e o app pede.", pronto = true),
    Modo("Importar extrato", "Pacote de dados da plataforma ou print da tela de ganhos", listOf("sem permissão", "fim do dia ou da semana", "Pro"),
        "Dentro das regras: seus dados, baixados por você (direito da LGPD).",
        "Não é na hora: serve para fechar o dia ou a semana.", pronto = true),
)

/**
 * Como as corridas entram no extrato. Uber, 99 e iFood não entregam as
 * corridas para outros apps: à mão é grátis; pela tela, pelos avisos e
 * importando o extrato são do Pro.
 */
@Composable
fun TelaModoRegistro(aoVoltar: () -> Unit, aoNotificacoes: () -> Unit = {}, aoTela: () -> Unit = {}, aoImportar: () -> Unit = {}) {
    val c = Tema.cores
    var escolhido by remember { mutableStateOf(MODOS.first()) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar ao perfil", aoVoltar)
        Moldura(
            "Configuração · corridas", "Como registrar suas corridas",
            "À mão, pela tela, pelos avisos ou importando o extrato",
            fim = "?",
        )
        BasicText(
            "Uber, 99 e iFood não entregam suas corridas para outros apps. Por isso o app lê o que aparece no seu celular ou o extrato que você baixa.",
            style = Tipos.corpo.copy(color = c.tinta2),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            MODOS.forEach { m ->
                val on = m === escolhido
                Column(
                    Modifier.fillMaxWidth()
                        .background(c.superficie, Raio.card)
                        .border(if (on) 2.dp else 1.dp, if (on) c.tinta else c.linhaForte, Raio.card)
                        .selectable(on, role = Role.RadioButton) { escolhido = m }
                        .padding(Espaco.e2),
                    verticalArrangement = Arrangement.spacedBy(Espaco.e1),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            BasicText(m.nome, style = Tipos.corpo.copy(color = if (m.pronto) c.tinta else c.tinta2, fontWeight = FontWeight.Bold))
                            BasicText(m.resumo, style = Tipos.corpo.copy(color = c.tinta2))
                        }
                        Box(
                            Modifier.size(22.dp).background(if (on) c.tinta else c.superficie, Raio.pilula).border(2.dp, if (on) c.tinta else c.linhaForte, Raio.pilula),
                            contentAlignment = Alignment.Center,
                        ) { if (on) Box(Modifier.size(8.dp).background(c.superficie, Raio.pilula)) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.meio), verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                        m.selos.forEach { s ->
                            BasicText(
                                s,
                                style = Tipos.corpo.copy(color = when (s) { "em breve" -> c.acaoTinta; "Pro" -> c.info; else -> c.tinta2 }, fontSize = Escala.rotulo, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.border(1.dp, when (s) { "em breve" -> c.acaoBorda; "Pro" -> c.info; else -> c.linhaForte }, Raio.pilula).padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().background(c.rebaixo, Raio.card).padding(Espaco.e2).semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(Espaco.e1),
        ) {
            BasicText(escolhido.nome.uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                BasicText("+", style = Tipos.corpo.copy(color = c.ok, fontWeight = FontWeight.Bold))
                BasicText(escolhido.bom, style = Tipos.corpo.copy(color = c.tinta))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                BasicText("−", style = Tipos.corpo.copy(color = c.erro, fontWeight = FontWeight.Bold))
                BasicText(escolhido.ruim, style = Tipos.corpo.copy(color = c.tinta))
            }
        }
        if (escolhido.nome == "Pelas notificações") BotaoAcao("Configurar notificações", aoNotificacoes)
        else if (escolhido.nome == "Sinal pela tela") BotaoAcao("Configurar o sinal pela tela", aoTela)
        else if (escolhido.nome == "Importar extrato") BotaoAcao("Importar extrato", aoImportar)
        else if (escolhido.pronto) BotaoAcao("Usar à mão", aoVoltar)
        else BotaoLinha("Ainda não está pronto · chega numa próxima versão", {}, Modifier.fillMaxWidth(), enabled = false)
    }
}
