package app.corridacerta.ui.telas.corridas

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.corridacerta.BuildConfig
import app.corridacerta.dados.PLATAFORMAS_POR_PACOTE
import app.corridacerta.dados.Veiculo
import app.corridacerta.notificacoes.LeitorNotificacoes
import app.corridacerta.notificacoes.leituraLigada
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.tema.Corrida as Tema
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos

/** Palavras que denunciam app de plataforma no nome (para mostrar primeiro). */
private val PISTAS = listOf("uber", "99", "ifood", "indrive", "entreg", "motorista", "driver", "lalamove", "loggi", "rappi")

private data class AppInstalado(val pacote: String, val nome: String, val pareceplataforma: Boolean)

/**
 * Registro pelas notificações: a pessoa escolhe de quais apps ler os avisos e
 * liga o acesso às notificações nas configurações do Android. A tela diz o que
 * é lido, o que nunca é lido e se o acesso está ligado.
 */
@Composable
fun TelaNotificacoes(dep: Dependencias, aoVoltar: () -> Unit) {
    val c = Tema.cores
    val contexto = LocalContext.current
    var v by remember { mutableStateOf(dep.veiculos.ler() ?: Veiculo()) }
    var ligada by remember { mutableStateOf(leituraLigada(contexto)) }
    var todos by remember { mutableStateOf(false) }

    // volta das configurações do Android: confere de novo se ficou ligado
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) ligada = leituraLigada(contexto) }
        ciclo.lifecycle.addObserver(obs)
        onDispose { ciclo.lifecycle.removeObserver(obs) }
    }

    val apps = remember {
        val pm = contexto.packageManager
        val principal = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(principal, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != contexto.packageName }
            .map { p ->
                val nome = PLATAFORMAS_POR_PACOTE[p] ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }.getOrDefault(p)
                AppInstalado(p, nome, p in PLATAFORMAS_POR_PACOTE || PISTAS.any { it in nome.lowercase() || it in p.lowercase() })
            }
            .sortedWith(compareByDescending<AppInstalado> { it.pareceplataforma }.thenBy { it.nome.lowercase() })
    }
    val visiveis = if (todos) apps else apps.filter { it.pareceplataforma || it.pacote in v.appsNotificacao }

    fun alternar(p: String) {
        val novo = v.copy(appsNotificacao = if (p in v.appsNotificacao) v.appsNotificacao - p else v.appsNotificacao + p)
        v = novo
        dep.veiculos.salvar(novo)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar", aoVoltar)
        Moldura(
            "Registro · pelas notificações", "Ler os avisos das plataformas",
            "A corrida só entra no extrato quando você confirma",
            fim = "?",
        )
        BasicText(
            "Quando a plataforma avisa \"corrida concluída · R$ 24,90\", a corrida vai para \"a conferir\" no extrato.",
            style = Tipos.corpo.copy(color = c.tinta2),
        )

        Column {
            BasicText("Ler os avisos de".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3), modifier = Modifier.padding(bottom = Espaco.e1).semantics { heading() })
            if (visiveis.isEmpty()) {
                BasicText("Nenhum app de plataforma encontrado neste celular. Toque em \"Mostrar todos os apps\" para escolher.", style = Tipos.corpo.copy(color = c.tinta2))
            }
            visiveis.forEach { a ->
                val on = a.pacote in v.appsNotificacao
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                        .toggleable(on, role = Role.Checkbox) { alternar(a.pacote) }
                        .padding(vertical = Espaco.e1),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
                ) {
                    BasicText(a.nome, Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
                    // marcado em tinta com o visto em fundo: o amarelo é do botão
                    Box(
                        Modifier.size(24.dp).background(if (on) c.tinta else c.rebaixo, Raio.controle).border(1.5.dp, if (on) c.tinta else c.linhaForte, Raio.controle),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icone(Icones.ok, c.fundo, tamanho = 16.dp) }
                }
            }
            Box(Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).clickable(role = Role.Button) { todos = !todos }, contentAlignment = Alignment.CenterStart) {
                BasicText(if (todos) "Mostrar só os de plataforma" else "Mostrar todos os apps", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
            }
            if (app.corridacerta.util.ModoTeste.ligado) {
                BasicText("App de teste: avisos postados pelo adb também são lidos.", style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.rotulo))
            }
        }

        Lista("O que ele lê", true, listOf("Só os avisos dos apps marcados acima", "Valor, km e minutos da corrida concluída"))
        Lista("O que ele nunca lê", false, listOf("Avisos de qualquer outro app (WhatsApp, banco, e-mail)", "Ofertas, chamadas e promoções das plataformas"))

        if (ligada) {
            Aviso("Acesso às notificações ligado. Os próximos avisos de corrida concluída aparecem em \"a conferir\" no extrato.", cor = c.ok)
            BotaoLinha("Desligar nas configurações do Android", { abrirConfiguracoes(contexto) }, Modifier.fillMaxWidth())
        } else {
            Column(
                Modifier.fillMaxWidth().background(c.rebaixo, Raio.card).padding(Espaco.e2),
                verticalArrangement = Arrangement.spacedBy(Espaco.meio),
            ) {
                BasicText("Como ligar".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
                listOf("Toque em \"Abrir configurações do Android\"", "Ative \"Corrida Certa\" em Acesso às notificações", "Volte: esta tela mostra que ficou ligado").forEachIndexed { i, t ->
                    BasicText("${i + 1}. $t", style = Tipos.corpo.copy(color = c.tinta))
                }
            }
            if (v.appsNotificacao.isEmpty() && !app.corridacerta.util.ModoTeste.ligado) Aviso("Marque pelo menos um app acima.")
            BotaoAcao("Abrir configurações do Android", { abrirConfiguracoes(contexto) })
        }
    }
}

@Composable
private fun Lista(titulo: String, bom: Boolean, itens: List<String>) {
    val c = Tema.cores
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        BasicText(titulo.uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
        itens.forEach { t ->
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                Icone(if (bom) Icones.ok else Icones.fechar, if (bom) c.ok else c.erro, tamanho = 20.dp)
                BasicText(t, style = Tipos.corpo.copy(color = c.tinta))
            }
        }
    }
}

private fun abrirConfiguracoes(contexto: android.content.Context) {
    val detalhe = if (android.os.Build.VERSION.SDK_INT >= 30) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, android.content.ComponentName(contexto, LeitorNotificacoes::class.java).flattenToString())
    } else null
    val geral = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    for (i in listOfNotNull(detalhe, geral)) {
        if (runCatching { contexto.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}
