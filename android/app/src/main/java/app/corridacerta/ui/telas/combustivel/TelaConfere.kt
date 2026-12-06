package app.corridacerta.ui.telas.combustivel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.Contribuicao
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Sobrelinha
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.Combustivel
import app.corridacerta.util.idade
import app.corridacerta.util.precoBomba
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt
import app.corridacerta.util.plural

/**
 * "Confere?": pôster de decisão. A pergunta ocupa a tela, as respostas ficam
 * embaixo, no alcance do polegar. O progresso são traços de faixa.
 */
@Composable
fun TelaConfere(dep: Dependencias, p: Conferir, rotuloVoltar: String, voltar: () -> Unit, informarOCerto: (Combustivel) -> Unit) {
    val c = Corrida.cores
    val escopo = rememberCoroutineScope()
    val comb = Combustivel.doCodigo(p.combustivel) ?: Combustivel.Gasolina
    var votando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    // salvo: girar o celular depois de votar não mostra os botões de voto de novo
    var depois by rememberSaveable(stateSaver = salvarComoJson(Contribuicao.serializer())) { mutableStateOf<Contribuicao?>(null) }

    fun votar(confere: Boolean) {
        if (votando) return
        escopo.launch {
            votando = true
            erro = null
            try {
                val onde = dep.localizacao.atual()
                if (onde == null) {
                    erro = "Não deu para saber onde você está. Ligue a localização e tente de novo."
                } else {
                    val r = dep.api.votar(dep.conta.garantirToken(), p.contribuicaoId, confere, onde)
                    if (confere) depois = r else informarOCerto(comb)
                }
            } catch (e: Exception) {
                erro = mensagemDeErro(e)
            } finally {
                votando = false
            }
        }
    }

    val score = depois?.score ?: p.score
    val necessario = depois?.requiredScore ?: p.necessario
    val traços = ceil(necessario).toInt().coerceIn(1, 6)
    val cheios = score.coerceAtLeast(0.0).let { kotlin.math.floor(it).toInt() }.coerceAtMost(traços)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { BotaoIcone(Icones.fechar, "Agora não", voltar) }

        Column(Modifier.padding(top = Espaco.e4), verticalArrangement = Arrangement.spacedBy(Espaco.e3)) {
            Sobrelinha("Conferir preço · ${p.postoNome}")
            // pergunta e número em textos separados: cada linha com a altura do seu tamanho
            Column(Modifier.semantics(mergeDescendants = true) { heading() }, verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                BasicText("${comb.comArtigo} está a", style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t4))
                BasicText(
                    buildAnnotatedString {
                        append(precoBomba((p.preco * 1000).roundToInt()))
                        withStyle(SpanStyle(color = c.acaoTinta)) { append("?") }
                    },
                    style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t7, fontWeight = FontWeight.ExtraBold),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                app.corridacerta.ui.componentes.Avatar(p.autor?.photoUrl, p.autor?.name, 40.dp, dep.api::baixarFoto)
                BasicText(
                    "Informado ${idade(p.criadoEm)} por ${p.autor?.name ?: "um motorista"}" +
                        (p.autor?.level?.let { " · ${app.corridacerta.util.nivelPublico(it)}" } ?: "") + ".",
                    style = Tipos.corpo.copy(color = c.tinta2),
                    modifier = Modifier.weight(1f),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                Row(
                    Modifier.fillMaxWidth().semantics { contentDescription = "$cheios de ${plural(traços, "confirmação", "confirmações")}" },
                    horizontalArrangement = Arrangement.spacedBy(Espaco.e1),
                ) {
                    repeat(traços) { i ->
                        val cheio = i < cheios
                        Box(
                            Modifier.weight(1f).height(8.dp)
                                .background(if (cheio) c.tinta else c.rebaixo, Raio.pilula)
                                .border(1.dp, if (cheio) c.tinta else c.linhaForte, Raio.pilula),
                        )
                    }
                }
                BasicText("$cheios de ${plural(traços, "confirmação", "confirmações")}".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            }
        }

        Spacer(Modifier.height(Espaco.e6))

        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            erro?.let { Aviso(it) }
            val d = depois
            if (d != null) {
                val faltam = ceil(d.requiredScore - d.score).toInt().coerceAtLeast(1)
                Aviso(
                    if (d.status == "confirmed") "Valeu! Preço confirmado: agora vale para todos."
                    else "Valeu! Falta${if (faltam == 1) "" else "m"} $faltam confirmaç${if (faltam == 1) "ão" else "ões"}.",
                    cor = c.ok,
                )
                BotaoLinha(rotuloVoltar, voltar, Modifier.fillMaxWidth())
            } else {
                if (votando) BotaoLinha("Enviando…", {}, Modifier.fillMaxWidth(), enabled = false)
                else BotaoAcao("Confere", { votar(true) })
                BotaoLinha("Está diferente · informar o certo", { votar(false) }, Modifier.fillMaxWidth(), enabled = !votando)
                Box(Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClick = voltar), contentAlignment = Alignment.Center) {
                    BasicText("Não vi a placa", style = Tipos.corpo.copy(color = c.tinta2))
                }
                BasicText(
                    "+2 pontos se a maioria concordar com você",
                    style = Tipos.corpo.copy(color = c.tinta2, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
