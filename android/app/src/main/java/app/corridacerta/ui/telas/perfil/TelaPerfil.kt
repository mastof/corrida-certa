package app.corridacerta.ui.telas.perfil

import app.corridacerta.dados.Inatividade
import java.time.Duration
import java.time.Instant
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.Fotos
import app.corridacerta.dados.paraExtrato
import app.corridacerta.dados.Usuario
import app.corridacerta.dados.definirNome
import app.corridacerta.dados.enviarFoto
import app.corridacerta.dados.removerFoto
import app.corridacerta.ui.componentes.Avatar
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.EstadoVazio
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.componentes.Sobrelinha
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import app.corridacerta.ui.componentes.PaginaLegal
import app.corridacerta.ui.componentes.abrirPaginaLegal
import app.corridacerta.util.nomeDoNivel
import app.corridacerta.util.pesoVoto
import kotlinx.coroutines.launch
import app.corridacerta.util.plural
import app.corridacerta.ui.telas.pro.PedidoPro
import app.corridacerta.dados.RecursoPro
import androidx.compose.runtime.collectAsState

/** Níveis da rota (DESIGN.md 6.8): km de reputação onde cada um começa. */
private data class Marco(val nivel: String, val km: Int, val peso: String, val beneficio: String)

private val MARCOS = listOf(
    Marco("confiavel", 200, "2×", "seu preço vale na hora"),
    Marco("colaborador", 50, "1,5×", "seus votos pesam mais"),
    Marco("novato", 0, "1×", "começo da rota"),
)

/** Quanto da estrada fica pintado: metade de baixo até o nível atual, mais o avanço dentro dele. */
fun preenchimentoDaRota(reputacao: Int): Float = when {
    reputacao >= 200 -> 1f
    reputacao >= 50 -> 0.5f + 0.35f * ((reputacao - 50) / 150f)
    else -> 0.12f + 0.3f * (reputacao.coerceAtLeast(0) / 50f)
}

/**
 * Aviso de perda de pontos por inatividade: só aparece quando falta uma semana
 * ou menos para perder, ou quando já está perdendo. Antes disso, silêncio.
 */
fun avisoDeInatividade(i: Inatividade, agora: Instant = Instant.now()): String? {
    val proxima = i.nextLossAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
    val ultima = runCatching { Instant.parse(i.lastActivityAt) }.getOrNull() ?: return null
    val parado = Duration.between(ultima, agora).toDays()
    val perdendo = parado >= i.graceDays
    val faltamH = Duration.between(agora, proxima).toHours().coerceAtLeast(0)
    if (!perdendo && faltamH > 7 * 24) return null
    val quando = when {
        faltamH < 24 -> "hoje"
        faltamH < 48 -> "amanhã"
        else -> "em ${(faltamH + 23) / 24} dias"
    }
    return if (perdendo) {
        "Faz ${plural(parado.toInt(), "dia", "dias")} que você não participa, e está perdendo ${plural(i.pointsPerWeek, "ponto", "pontos")} por semana. Informe, confira ou avalie um posto para parar a perda (a próxima é $quando)."
    } else {
        "Faz ${plural(parado.toInt(), "dia", "dias")} que você não participa. Se não informar, conferir ou avaliar um posto, perde ${plural(i.pointsPerWeek, "ponto", "pontos")} $quando."
    }
}

@Composable
fun TelaPerfil(dep: Dependencias, aoSair: () -> Unit = {}) {
    var tentativa by remember { mutableIntStateOf(0) }
    var usuario by remember { mutableStateOf<Usuario?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    // a tela aberta volta depois de girar ou trocar de aba
    var editando by rememberSaveable { mutableStateOf(false) }
    var sub by rememberSaveable { mutableStateOf<SubPerfil?>(null) }
    val contexto = LocalContext.current
    BackHandler(enabled = editando) { editando = false }

    // Configuração: cada item abre a sua tela (com rolagem própria) no lugar do perfil
    when (sub) {
        SubPerfil.Veiculo -> { app.corridacerta.ui.telas.veiculo.TelaVeiculo(dep, aoSair = { sub = null }); return }
        SubPerfil.Plataformas -> { app.corridacerta.ui.telas.veiculo.TelaVeiculo(dep, abrirEtapa = app.corridacerta.ui.telas.veiculo.Etapa.Plataformas, aoSair = { sub = null }); return }
        SubPerfil.Manutencao -> { app.corridacerta.ui.telas.veiculo.TelaVeiculo(dep, abrirEtapa = app.corridacerta.ui.telas.veiculo.Etapa.Manutencao, aoSair = { sub = null }); return }
        SubPerfil.Registro -> { BackHandler { sub = null }; app.corridacerta.ui.telas.corridas.TelaModoRegistro(aoVoltar = { sub = null }, aoNotificacoes = { PedidoPro.usar(contexto, RecursoPro.Avisos) { sub = SubPerfil.LeituraNotificacoes } }, aoTela = { PedidoPro.usar(contexto, RecursoPro.SinalTela) { sub = SubPerfil.LeituraTela } }, aoImportar = { PedidoPro.usar(contexto, RecursoPro.Importar) { sub = SubPerfil.Importar } }); return }
        SubPerfil.LeituraTela -> { BackHandler { sub = SubPerfil.Registro }; app.corridacerta.ui.telas.corridas.TelaLeituraTela(aoVoltar = { sub = SubPerfil.Registro }, aoSimular = { sub = SubPerfil.Simulador }); return }
        SubPerfil.Simulador -> { BackHandler { sub = SubPerfil.LeituraTela }; app.corridacerta.ui.telas.corridas.TelaSimuladorOferta { sub = SubPerfil.LeituraTela }; return }
        SubPerfil.LeituraNotificacoes -> { BackHandler { sub = SubPerfil.Registro }; app.corridacerta.ui.telas.corridas.TelaNotificacoes(dep) { sub = SubPerfil.Registro }; return }
        SubPerfil.Importar -> { BackHandler { sub = SubPerfil.Registro }; app.corridacerta.ui.telas.corridas.TelaImportar(dep) { sub = SubPerfil.Registro }; return }
        SubPerfil.ApagarConta -> { BackHandler { sub = null }; TelaApagarConta(dep, aoVoltar = { sub = null }, aoApagada = aoSair); return }
        null -> {}
    }

    LaunchedEffect(tentativa) {
        erro = null
        try {
            usuario = dep.conta.perfil()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // rede ou resposta fora do formato: mostra o erro em vez de fechar o app
            erro = mensagemDeErro(e)
        }
    }

    val u = usuario
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Espaco.e2, vertical = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        when {
            u == null && erro != null -> {
                Moldura("Perfil · sua conta", "Seu perfil", "Não deu para abrir sua conta")
                EstadoVazio(Icones.semSinal, "Não deu para ler seus pontos", "${erro} Seu extrato e seus pontos continuam guardados na conta.") {
                    BotaoLinha("Tentar de novo", { tentativa++ }, Modifier.fillMaxWidth())
                }
            }
            u == null -> Moldura("Perfil · sua conta", "Seu perfil", "Abrindo sua conta…")
            editando -> EditarPerfil(dep, u, aoSalvar = { usuario = it.copy(inactivity = u.inactivity) }, aoFechar = { editando = false })
            else -> {
                Identidade(dep, u) { editando = true }
                u.inactivity?.let { avisoDeInatividade(it) }?.let { Aviso(it) }
                Configuracao(dep, aoAbrir = { sub = it }, aoEditarPerfil = { editando = true }, aoSair = aoSair)
                RotaDeNiveis(u)
                ComoSomarPontos(u.inactivity)
            }
        }
    }
}

@Composable
private fun Identidade(dep: Dependencias, u: Usuario, editar: () -> Unit) {
    val c = Corrida.cores
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sobrelinha("Seu perfil · ${nomeDoNivel(u.level)}", Modifier.weight(1f))
            app.corridacerta.ui.componentes.BotaoInfo("Seu perfil", listOf(
                    app.corridacerta.ui.componentes.TopicoInfo("Sua conta", "Você entra com e-mail e senha; o e-mail serve para recuperar a senha e não aparece para os outros motoristas. Nome e foto são opcionais e aparecem nas suas avaliações e nos preços que você informa."),
                    app.corridacerta.ui.componentes.TopicoInfo("Pontos e níveis", "Novato, Colaborador (50 pontos) e Confiável (200). O nível dá peso ao seu voto; no Confiável, seu preço vale na hora."),
                    app.corridacerta.ui.componentes.TopicoInfo("Como ganhar e perder", "Preço confirmado: +10. Votou com a maioria: +2. Contra a maioria: −2. Preço rejeitado: −15. Depois de 30 dias sem informar, conferir ou avaliar, perde 5 pontos por semana."),
                ))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
            Box(Modifier.size(72.dp).clickable(role = Role.Button, onClickLabel = "Trocar foto", onClick = editar)) {
                Avatar(u.photoUrl, u.name, 72.dp, dep.api::baixarFoto, destaque = true)
                Box(
                    Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(28.dp)
                        .background(c.tinta, CircleShape).border(2.dp, c.fundo, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icone(Icones.camera, c.fundo, tamanho = 14.dp) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                BasicText(
                    buildAnnotatedString {
                        append(u.name ?: "Sem nome")
                        withStyle(SpanStyle(color = c.acaoTinta)) { append(".") }
                    },
                    style = Tipos.display.copy(color = if (u.name != null) c.tinta else c.tinta2),
                    modifier = Modifier.semantics { heading() },
                )
                BasicText("${plural(u.reputation, "ponto", "pontos")} · voto vale ${pesoVoto(u.voteWeight)}", style = Tipos.corpo.copy(color = c.tinta2))
            }
            BotaoIcone(Icones.lapis, "Editar nome e foto", editar)
        }
        BarraDoRanking(u)
    }
}

/** Situação no ranking logo abaixo do nome: nível, avanço até o próximo e quanto falta. */
data class AvancoNivel(val atual: String, val proximo: String?, val fracao: Float, val faltam: Int)

internal fun avancoNivel(reputacao: Int, nivel: String): AvancoNivel {
    val atual = if (nivel == "suspeito") "novato" else nivel
    val i = MARCOS.indexOfFirst { it.nivel == atual }.coerceAtLeast(0)
    val base = MARCOS[i].km
    val prox = MARCOS.getOrNull(i - 1) ?: return AvancoNivel(atual, null, 1f, 0)
    val fracao = ((reputacao - base).toFloat() / (prox.km - base)).coerceIn(0f, 1f)
    return AvancoNivel(atual, prox.nivel, fracao, (prox.km - reputacao).coerceAtLeast(0))
}

@Composable
private fun BarraDoRanking(u: Usuario) {
    val c = Corrida.cores
    val a = avancoNivel(u.reputation, u.level)
    Column(
        Modifier.fillMaxWidth().padding(top = Espaco.e1).background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e2)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Espaco.e1),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText(nomeDoNivel(a.atual), Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
            BasicText(
                a.proximo?.let { "próximo: ${nomeDoNivel(it)} · ${MARCOS.first { m -> m.nivel == it }.km} pts" } ?: "nível mais alto",
                style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo),
            )
        }
        // a mesma estrada da rota de níveis, deitada: trilho com faixa tracejada, pintado até onde chegou
        Box(
            Modifier.fillMaxWidth().height(14.dp).background(c.rebaixo, Raio.pilula).border(1.dp, c.linha, Raio.pilula)
                .drawBehind {
                    drawLine(c.linhaForte, Offset(7.dp.toPx(), size.height / 2), Offset(size.width - 7.dp.toPx(), size.height / 2), 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                }
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(a.fracao, 0f..1f) },
        ) {
            // pintada em tinta: o amarelo da tela fica com a rota de níveis
            if (u.level != "suspeito") Box(Modifier.fillMaxHeight().fillMaxWidth(a.fracao.coerceAtLeast(0.04f)).background(c.tinta, Raio.pilula))
        }
        BasicText(
            buildAnnotatedString {
                when {
                    u.level == "suspeito" -> append("Pontos abaixo de zero: seu voto vale 0,5× até voltar a somar.")
                    a.proximo == null -> append("Seu preço vale na hora.")
                    else -> {
                        append(if (a.faltam == 1) "Falta " else "Faltam ")
                        withStyle(SpanStyle(color = c.tinta, fontWeight = FontWeight.Bold)) { append("${a.faltam}") }
                        append(if (a.faltam == 1) " ponto" else " pontos")
                        append(" para ${nomeDoNivel(a.proximo)}")
                    }
                }
            },
            style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo),
        )
    }
}

@Composable
private fun RotaDeNiveis(u: Usuario) {
    val c = Corrida.cores
    val atual = if (u.level == "suspeito") "novato" else u.level
    val idxAtual = MARCOS.indexOfFirst { it.nivel == atual }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
        // a estrada: trilho, faixa tracejada no meio, pintado em amarelo até onde a pessoa chegou
        Box(Modifier.width(56.dp).fillMaxHeight().semantics { contentDescription = if (u.reputation >= 200) "Rota de níveis: nível Confiável alcançado" else "Rota de níveis: ${plural(u.reputation, "ponto", "pontos")} de 200 para Confiável" }, contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.width(24.dp).fillMaxHeight().background(c.rebaixo, Raio.pilula).border(1.dp, c.linha, Raio.pilula).drawBehind {
                drawLine(c.linhaForte, Offset(size.width / 2, 12.dp.toPx()), Offset(size.width / 2, size.height - 12.dp.toPx()), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            })
            Box(Modifier.width(24.dp).fillMaxHeight(preenchimentoDaRota(u.reputation)).background(c.acao, Raio.pilula).border(1.dp, c.acaoBorda, Raio.pilula))
        }
        Column(Modifier.weight(1f)) {
            MARCOS.forEachIndexed { i, m ->
                when {
                    i == idxAtual -> {
                        val proximo = MARCOS.getOrNull(i - 1)
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = Espaco.e1).border(1.5.dp, c.tinta, Raio.card).background(c.superficie, Raio.card).padding(Espaco.e2),
                            verticalArrangement = Arrangement.spacedBy(Espaco.e1),
                        ) {
                            BasicText("Você está aqui · ${plural(u.reputation, "ponto", "pontos")}".uppercase(), style = Tipos.rotulo.copy(color = c.acaoTinta))
                            BasicText(nomeDoNivel(m.nivel), style = Tipos.display.copy(fontSize = Escala.t3, color = c.tinta))
                            if (u.level == "suspeito") {
                                BasicText("Pontos abaixo de zero: seu voto vale 0,5× até voltar a somar.", style = Tipos.corpo.copy(color = c.tinta2))
                            } else if (proximo != null) {
                                BasicText(
                                    buildAnnotatedString {
                                        val faltam = proximo.km - u.reputation
                                        append(if (faltam == 1) "Falta " else "Faltam ")
                                        withStyle(SpanStyle(color = c.tinta, fontWeight = FontWeight.Bold)) { append("$faltam") }
                                        append(if (faltam == 1) " ponto" else " pontos")
                                        append(" para ${nomeDoNivel(proximo.nivel)}")
                                    },
                                    style = Tipos.corpo.copy(color = c.tinta2),
                                )
                            } else {
                                BasicText("Nível mais alto: seu preço vale na hora.", style = Tipos.corpo.copy(color = c.tinta2))
                            }
                        }
                    }
                    else -> {
                        val feito = i > idxAtual
                        Column(Modifier.padding(vertical = Espaco.e1), verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                                Icone(if (feito) Icones.ok else Icones.cadeado, if (feito) c.ok else c.tinta3, tamanho = 16.dp)
                                BasicText(
                                    (if (feito) "Km ${m.km} · concluído" else "Km ${m.km}").uppercase(),
                                    style = Tipos.rotulo.copy(color = if (feito) c.ok else c.tinta3),
                                )
                            }
                            BasicText(nomeDoNivel(m.nivel), style = Tipos.display.copy(fontSize = Escala.t2, color = if (feito) c.tinta else c.tinta2))
                            BasicText("Voto ${m.peso} · ${m.beneficio}", style = Tipos.corpo.copy(color = c.tinta2))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComoSomarPontos(inatividade: Inatividade?) {
    val c = Corrida.cores
    Column {
        BasicText("Como somar pontos".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3), modifier = Modifier.padding(bottom = Espaco.e1))
        for ((texto, valor, bom) in listOf(
            Triple("Seu preço confirmado", "+10", true),
            Triple("Votou com a maioria", "+2", true),
            Triple("Votou contra a maioria", "−2", false),
            Triple("Seu preço rejeitado", "−15", false),
            Triple(
                "${inatividade?.graceDays ?: 30} dias sem informar, conferir ou avaliar",
                "−${inatividade?.pointsPerWeek ?: 5}/semana",
                false,
            ),
        )) {
            Row(
                Modifier.fillMaxWidth().drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(vertical = Espaco.e1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(texto, Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta))
                BasicText(valor, style = Tipos.numero.copy(fontSize = Escala.t1, color = if (bom) c.ok else c.erro))
            }
        }
    }
}

/** Editar nome e foto (aparecem junto dos comentários nos postos). */
@Composable
private fun EditarPerfil(dep: Dependencias, u: Usuario, aoSalvar: (Usuario) -> Unit, aoFechar: () -> Unit) {
    val c = Corrida.cores
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var nome by rememberSaveable { mutableStateOf(u.name ?: "") }
    var atual by remember { mutableStateOf(u) }
    var ocupado by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // texto, é erro

    fun rodar(rotulo: String, acao: suspend () -> Usuario, ok: String) {
        if (ocupado != null) return
        escopo.launch {
            ocupado = rotulo
            aviso = try {
                atual = acao(); aoSalvar(atual); ok to false
            } catch (e: Exception) {
                mensagemDeErro(e) to true
            }
            ocupado = null
        }
    }

    val escolherFoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) rodar("Enviando foto…", { dep.conta.enviarFoto(dep.api, Fotos.prepararParaPerfil(contexto, uri)) }, "Foto atualizada.")
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { BotaoIcone(Icones.fechar, "Fechar edição", aoFechar) }
    Moldura("Seu perfil · editar", "Nome e foto", "Aparecem nas suas avaliações e nos preços que você informa")

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
        Avatar(atual.photoUrl, nome.ifBlank { null }, 120.dp, dep.api::baixarFoto, destaque = true)
        Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BotaoLinha(if (atual.photoUrl == null) "Escolher foto" else "Trocar foto", {
                escolherFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }, Modifier.weight(1f))
            if (atual.photoUrl != null) {
                Box(
                    Modifier.weight(1f).heightIn(min = Espaco.alvoCta).clickable(role = Role.Button) {
                        rodar("Removendo foto…", { dep.conta.removerFoto(dep.api) }, "Foto removida.")
                    },
                    contentAlignment = Alignment.Center,
                ) { BasicText("Remover foto", style = Tipos.corpo.copy(color = c.tinta2, fontWeight = FontWeight.SemiBold)) }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        BasicText("Seu nome".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
        BasicTextField(
            value = nome,
            onValueChange = { if (it.length <= 40) nome = it },
            singleLine = true,
            textStyle = Tipos.corpo.copy(color = c.tinta, fontSize = Escala.t1),
            cursorBrush = SolidColor(c.tinta),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Espaco.alvoCta)
                .background(c.superficie, Raio.controle)
                .border(1.dp, c.linhaForte, Raio.controle)
                .padding(horizontal = Espaco.e2, vertical = Espaco.e2)
                .semantics { contentDescription = "Seu nome" },
            decorationBox = { campo ->
                Box {
                    if (nome.isEmpty()) BasicText("Como os motoristas vão te ver", style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.t1))
                    campo()
                }
            },
        )
        Row {
            BasicText("Sem link nem @. Pode deixar vazio.", Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta2))
            BasicText("${nome.length}/40", style = Tipos.numero.copy(color = c.tinta2, fontSize = Escala.corpo))
        }
    }

    aviso?.let { (texto, ehErro) -> Aviso(texto, cor = if (ehErro) c.erro else c.ok) }
    val o = ocupado
    if (o != null) BotaoLinha(o, {}, Modifier.fillMaxWidth(), enabled = false)
    else if (nome.trim() != (atual.name ?: "")) BotaoAcao("Salvar nome", { rodar("Salvando…", { dep.conta.definirNome(dep.api, nome.trim()) }, if (nome.isBlank()) "Nome removido." else "Nome salvo.") })
    else BotaoLinha("Pronto", aoFechar, Modifier.fillMaxWidth())
}

private enum class SubPerfil { Veiculo, Plataformas, Manutencao, Registro, LeituraNotificacoes, LeituraTela, Simulador, Importar, ApagarConta }

/** Perfil › Configuração: tudo o que a pessoa configurou, cada item abre a sua etapa. */
@Composable
private fun Configuracao(dep: Dependencias, aoAbrir: (SubPerfil) -> Unit, aoEditarPerfil: () -> Unit, aoSair: () -> Unit) {
    val c = Corrida.cores
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val v = remember { dep.veiculos.ler() ?: app.corridacerta.dados.Veiculo() }
    val energias = (listOf(v.combustivel) + v.outrosCombustiveis).distinct().joinToString(" + ") { app.corridacerta.dados.Energias.de(it).curto }
    val custoKm = app.corridacerta.dados.Custo.paraExtrato(v, null)
    var confirmarSaida by remember { mutableStateOf(false) }
    val lembrete = app.corridacerta.dados.Custo.lembretes(v, app.corridacerta.dados.Custo.hodometroProjetado(v, java.time.Instant.now())).firstOrNull()
    Column {
        BasicText("Configuração".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3), modifier = Modifier.padding(bottom = Espaco.e1).semantics { heading() })
        if (app.corridacerta.util.ModoTeste.versaoDeTeste) Aviso(
            "Versão de teste: o Pro está liberado e a captura das telas vem ligada. Ela salva no celular só o texto das ofertas, sem nomes, ruas e telefones, e não grava vídeo. Para mandar, use Registro de corridas › Sinal pela tela › exportar o arquivo.",
            Modifier.padding(bottom = Espaco.e2),
            cor = c.info,
        )
        val pro by app.corridacerta.dados.Pro.estado.collectAsState()
        val ehPro = app.corridacerta.dados.Pro.ativo(contexto)
        ItemConfig("Corrida Certa Pro", if (app.corridacerta.util.ModoTeste.versaoDeTeste) "Liberado na versão de teste" else if (ehPro) (if (pro.trial) "Teste grátis ativo" else if (pro.source == "cortesia") "Cortesia ativa" else "Assinatura ativa") + " · toque para ver" else "Grátis · conheça o Pro (7 dias grátis)") { PedidoPro.abrir() }
        ItemConfig("Seu veículo",
            if (v.cadastrado) "${v.tipo.rotulo} · $energias" + (custoKm?.let { " · ${app.corridacerta.util.reais(it)} por km" } ?: "") else "Ainda não configurado") { aoAbrir(SubPerfil.Veiculo) }
        ItemConfig("Registro de corridas",
            if (app.corridacerta.notificacoes.leituraLigada(contexto) && v.appsNotificacao.isNotEmpty())
                "À mão + avisos de " + v.appsNotificacao.joinToString(", ") { app.corridacerta.notificacoes.nomeDaPlataforma(contexto, it) }
            else "À mão · avisos das plataformas desligados"
            + if (app.corridacerta.tela.leituraTelaLigada(contexto)) " · sinal pela tela ligado" else "") { aoAbrir(SubPerfil.Registro) }
        ItemConfig("Plataformas e regra",
            (v.plataformas.joinToString(", ").ifEmpty { "Nenhuma marcada" }) + " · corrida boa: ${app.corridacerta.util.reais(v.minimoPorKm)}/km") { aoAbrir(SubPerfil.Plataformas) }
        ItemConfig("Manutenção e lembretes",
            lembrete?.let { if (it.faltamKm < 0) "${it.nome}: passou do prazo" else "${it.nome} em cerca de ${it.faltamKm} km" } ?: "Óleo, pneus e revisão") { aoAbrir(SubPerfil.Manutencao) }
        ItemConfig("Nome e foto", "Aparecem nas avaliações e nos preços", aoEditarPerfil)
        ItemConfig("Notificações", "Lembretes de manutenção") {
            runCatching {
                contexto.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, contexto.packageName)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        // o relatório de erro é sempre automático; o print da tela do app só vai se a pessoa ligar
        var comPrint by remember { mutableStateOf(app.corridacerta.erros.RelatorioErros.printLigado(contexto)) }
        ItemConfig("Relatório de erros", if (comPrint) "Automático, com print da tela do app · toque para mandar sem print" else "Automático, sem print · toque para mandar com print") {
            comPrint = !comPrint
            app.corridacerta.erros.RelatorioErros.definirPrint(contexto, comPrint)
        }
        if (app.corridacerta.util.ModoTeste.ligado) ItemConfig("Testar relatório de erro", "Só na versão de teste: manda um erro de mentira") {
            app.corridacerta.erros.RelatorioErros.registrar(IllegalStateException("Erro de teste do relatório (app de debug)"))
        }
        ItemConfig("Conta", dep.conta.email ?: "Sem e-mail ligado a esta conta") { confirmarSaida = !confirmarSaida }
        if (confirmarSaida) {
            Column(Modifier.padding(vertical = Espaco.e1), verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                Aviso("Sair desta conta neste celular? Seu extrato e seu veículo continuam guardados na conta.")
                Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                    BotaoLinha("Cancelar", { confirmarSaida = false }, Modifier.weight(1f))
                    BotaoLinha("Sair da conta", { dep.conta.sair(); aoSair() }, Modifier.weight(1f))
                }
            }
        }
        ItemConfig("Termos de uso", "As regras do app, dos preços e do Pro") { abrirPaginaLegal(contexto, PaginaLegal.Termos) }
        ItemConfig("Política de privacidade", "O que o app guarda, com quem e seus direitos") { abrirPaginaLegal(contexto, PaginaLegal.Privacidade) }
        ItemConfig("Apagar minha conta", "Apaga corridas, veículo, e-mail e senha do servidor") { aoAbrir(SubPerfil.ApagarConta) }
    }
}

@Composable
private fun ItemConfig(nome: String, resumo: String, aoTocar: () -> Unit) {
    val c = Corrida.cores
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .clickable(role = Role.Button, onClickLabel = "Abrir $nome", onClick = aoTocar)
            .padding(vertical = Espaco.e1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(nome, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
            BasicText(resumo, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
        }
        // chevron da Lucide: o "voltar" virado para a direita
        Icone(Icones.avancar, c.tinta3, tamanho = 20.dp)
    }
}
