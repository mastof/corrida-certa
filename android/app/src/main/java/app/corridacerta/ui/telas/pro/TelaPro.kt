package app.corridacerta.ui.telas.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import app.corridacerta.assinatura.OfertaPlano
import app.corridacerta.assinatura.ResultadoCompra
import app.corridacerta.dados.AvisoPro
import app.corridacerta.dados.GRATIS
import app.corridacerta.dados.Planos
import app.corridacerta.dados.Pro
import app.corridacerta.dados.RecursoPro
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
import app.corridacerta.util.reais
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).withZone(ZoneId.systemDefault())

private fun Context.atividade(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Selo "Pro" (pílula com borda, sem amarelo: o amarelo é do botão de assinar). */
@Composable
fun SeloPro(modifier: Modifier = Modifier) {
    val c = Tema.cores
    BasicText(
        "Pro",
        modifier.border(1.dp, c.info, Raio.pilula).padding(horizontal = 8.dp, vertical = 1.dp),
        style = Tipos.rotulo.copy(color = c.info, fontWeight = FontWeight.Bold),
    )
}

/**
 * Corrida Certa Pro: guias "Grátis" e "Pro" (o que cada um tem), os planos com
 * o preço da Play Store e o botão de inscrever (7 dias grátis na primeira vez).
 * Quem já é Pro vê a situação e o atalho para gerenciar na Play Store.
 */
@Composable
fun TelaPro(dep: Dependencias, aoVoltar: () -> Unit, destaque: RecursoPro? = null) {
    val c = Tema.cores
    val contexto = LocalContext.current
    val situacao by Pro.estado.collectAsState()
    val ehPro = Pro.ativoEm(situacao, Instant.now())
    var guia by remember { mutableStateOf("pro") }
    var ofertas by remember { mutableStateOf<List<OfertaPlano>?>(null) }
    var plano by remember { mutableStateOf("anual") }
    var aviso by remember { mutableStateOf<String?>(null) }
    var feito by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // atualiza do servidor (cortesia dada no painel, renovação)
        runCatching { dep.conta.perfil().pro?.let { Pro.atualizar(contexto, it) } }
        ofertas = dep.assinatura?.ofertas().orEmpty()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar", aoVoltar)
        Moldura(
            if (ehPro) "Você é Pro" else "Corrida Certa Pro",
            if (ehPro) "Tudo liberado" else "Deixe o app trabalhar por você",
            if (ehPro) descricaoSituacao(situacao) else "${Planos.DIAS_TESTE} dias grátis. Cancele quando quiser na Play Store.",
        )

        destaque?.takeIf { !ehPro }?.let {
            Column(Modifier.fillMaxWidth().background(c.rebaixo, Raio.card).padding(Espaco.e2), verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                    BasicText(it.nome, Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
                    SeloPro()
                }
                BasicText(it.porque, style = Tipos.corpo.copy(color = c.tinta2))
            }
        }

        // guias
        Row(Modifier.fillMaxWidth().border(1.dp, c.linhaForte, Raio.pilula).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("gratis" to "Grátis", "pro" to "Pro").forEach { (id, rotulo) ->
                val on = guia == id
                Box(
                    Modifier.weight(1f).heightIn(min = Espaco.alvo)
                        .background(if (on) c.tinta else c.superficie, Raio.pilula)
                        .selectable(on, role = Role.Tab) { guia = id },
                    contentAlignment = Alignment.Center,
                ) { BasicText(rotulo, style = Tipos.corpo.copy(color = if (on) c.fundo else c.tinta2, fontWeight = FontWeight.SemiBold)) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            if (guia == "gratis") {
                BasicText("SEMPRE GRÁTIS, SEM ANÚNCIO", style = Tipos.rotulo.copy(color = c.tinta3))
                GRATIS.forEach { LinhaItem(it, null) }
            } else {
                BasicText(if (ehPro) "LIBERADO NA SUA CONTA" else "O PRO LIBERA", style = Tipos.rotulo.copy(color = c.tinta3))
                RecursoPro.entries.forEach { LinhaItem(it.nome, it.porque) }
                BasicText("E tudo o que é grátis continua grátis.", style = Tipos.corpo.copy(color = c.tinta2))
            }
        }

        if (!ehPro && !feito) {
            val lista = ofertas
            Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                BasicText("PLANO", style = Tipos.rotulo.copy(color = c.tinta3))
                listOf("anual", "mensal").forEach { id ->
                    val oferta = lista?.firstOrNull { it.plano == id }
                    val preco = oferta?.preco ?: reais(if (id == "anual") Planos.ANUAL else Planos.MENSAL)
                    CartaoPlano(
                        titulo = if (id == "anual") "Anual" else "Mensal",
                        preco = if (id == "anual") "$preco por ano" else "$preco por mês",
                        detalhe = if (id == "anual") "${Planos.descontoAnual}% mais barato que 12 meses · ${reais(Planos.ANUAL / 12)} por mês" else "Pode cancelar a qualquer mês",
                        escolhido = plano == id,
                    ) { plano = id }
                }
            }
            aviso?.let { Aviso(it) }
            val oferta = lista?.firstOrNull { it.plano == plano }
            BotaoAcao(if (oferta?.comTeste != false) "Inscrever-se · ${Planos.DIAS_TESTE} dias grátis" else "Inscrever-se", {
                aviso = null
                val atividade = contexto.atividade()
                when {
                    lista == null -> aviso = "Conferindo os planos na Play Store…"
                    oferta == null || atividade == null || dep.assinatura == null ->
                        aviso = "A assinatura só funciona no app baixado pela Play Store. Neste celular ela não está disponível."
                    else -> dep.assinatura.comprar(atividade, oferta) { r ->
                        when (r) {
                            ResultadoCompra.Feita -> feito = true
                            ResultadoCompra.Cancelada -> Unit
                            ResultadoCompra.Pendente -> aviso = "Pagamento pendente: o Pro libera assim que a Play Store confirmar."
                            is ResultadoCompra.Erro -> aviso = r.mensagem
                        }
                    }
                }
            })
            BasicText(
                "A cobrança é feita pela Google Play na sua conta Google. Depois do teste, renova sozinha até você cancelar na Play Store. Seus dados continuam seus: se o Pro acabar, nada é apagado.",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo),
            )
            BotaoLinha("Agora não", aoVoltar, Modifier.fillMaxWidth())
        } else {
            if (feito) Aviso("Pronto! O Pro está liberado. Bom trabalho na rua.", cor = c.ok)
            if (situacao.source == "play") {
                BotaoLinha("Gerenciar assinatura na Play Store", {
                    runCatching {
                        contexto.startActivity(
                            Intent(Intent.ACTION_VIEW, "https://play.google.com/store/account/subscriptions?sku=${Planos.PRODUTO}&package=${contexto.packageName}".toUri())
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }, Modifier.fillMaxWidth())
            }
            BotaoAcao("Pronto", aoVoltar)
        }
    }
}

private fun descricaoSituacao(s: app.corridacerta.dados.SituacaoPro): String {
    val ate = s.until?.let { runCatching { DATA.format(Instant.parse(it)) }.getOrNull() }
    return when {
        s.source == "cortesia" -> "Pro de cortesia${ate?.let { " até $it" } ?: ""}."
        s.trial -> "Teste grátis até ${ate ?: "—"}${if (s.autoRenew == true) ", depois renova sozinho" else ""}."
        s.autoRenew == true -> "Plano ${s.plan ?: ""}, renova em ${ate ?: "—"}."
        else -> "Plano ${s.plan ?: ""}, vale até ${ate ?: "—"}. A renovação está desligada."
    }
}

@Composable
private fun LinhaItem(titulo: String, detalhe: String?) {
    val c = Tema.cores
    Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1), verticalAlignment = Alignment.Top) {
        Icone(Icones.ok, c.ok, Modifier.padding(top = 2.dp), tamanho = 20.dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(titulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = if (detalhe != null) FontWeight.SemiBold else FontWeight.Normal))
            detalhe?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo)) }
        }
    }
}

@Composable
private fun CartaoPlano(titulo: String, preco: String, detalhe: String, escolhido: Boolean, aoEscolher: () -> Unit) {
    val c = Tema.cores
    Row(
        Modifier.fillMaxWidth()
            .background(c.superficie, Raio.card)
            .border(if (escolhido) 2.dp else 1.dp, if (escolhido) c.tinta else c.linhaForte, Raio.card)
            .selectable(escolhido, role = Role.RadioButton, onClick = aoEscolher)
            .padding(Espaco.e2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(titulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
            BasicText(preco, style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1))
            BasicText(detalhe, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
        }
        Box(
            Modifier.size(22.dp).background(if (escolhido) c.tinta else c.superficie, Raio.pilula).border(2.dp, if (escolhido) c.tinta else c.linhaForte, Raio.pilula),
            contentAlignment = Alignment.Center,
        ) { if (escolhido) Box(Modifier.size(8.dp).background(c.superficie, Raio.pilula)) }
    }
}

/** Alerta de recurso Pro: aparece quando a pessoa toca num recurso que o grátis não tem. */
@Composable
fun AlertaPro(recurso: RecursoPro, aoInscrever: () -> Unit, aoFechar: () -> Unit) {
    val c = Tema.cores
    Dialog(onDismissRequest = aoFechar) {
        Column(
            Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e3),
            verticalArrangement = Arrangement.spacedBy(Espaco.e2),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                BasicText("RECURSO", style = Tipos.rotulo.copy(color = c.tinta3))
                SeloPro()
            }
            BasicText(recurso.nome, style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t2))
            BasicText(recurso.porque, style = Tipos.corpo.copy(color = c.tinta2))
            BasicText("${Planos.DIAS_TESTE} dias grátis, depois a partir de ${reais(Planos.ANUAL / 12)} por mês no plano anual.", style = Tipos.corpo.copy(color = c.tinta))
            BotaoAcao("Inscrever-se · ${Planos.DIAS_TESTE} dias grátis", aoInscrever)
            BotaoLinha("Agora não", aoFechar, Modifier.fillMaxWidth())
        }
    }
}

/** Aviso do fim do Pro (ou que ele acaba logo). Aparece uma vez. */
@Composable
fun AlertaFimPro(aviso: AvisoPro, aoInscrever: () -> Unit, aoFechar: () -> Unit) {
    val c = Tema.cores
    Dialog(onDismissRequest = aoFechar) {
        Column(
            Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e3),
            verticalArrangement = Arrangement.spacedBy(Espaco.e2),
        ) {
            when (aviso) {
                is AvisoPro.AcabaLogo -> {
                    BasicText(if (aviso.emTeste) "SEU TESTE GRÁTIS" else "SEU PRO", style = Tipos.rotulo.copy(color = c.tinta3))
                    BasicText("Acaba em ${aviso.dias} ${if (aviso.dias == 1L) "dia" else "dias"}", style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t2))
                    BasicText("A renovação está desligada. Para continuar com o sinal da oferta, os avisos, a importação e os relatórios, assine de novo.", style = Tipos.corpo.copy(color = c.tinta2))
                    BotaoAcao("Continuar no Pro", aoInscrever)
                }
                AvisoPro.Acabou -> {
                    BasicText("SEU PRO ACABOU", style = Tipos.rotulo.copy(color = c.tinta3))
                    BasicText("Nada foi apagado", style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t2))
                    BasicText("Pararam: o sinal da oferta pela tela, as corridas pelos avisos, a importação, o PDF e a planilha, e as metas separadas (voltam a sair da meta por dia). O resto do app continua grátis.", style = Tipos.corpo.copy(color = c.tinta2))
                    BotaoAcao("Assinar de novo", aoInscrever)
                }
            }
            BotaoLinha("Entendi", aoFechar, Modifier.fillMaxWidth())
        }
    }
}
