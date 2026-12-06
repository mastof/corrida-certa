package app.corridacerta.ui.telas.corridas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.Corrida
import app.corridacerta.dados.Custo
import app.corridacerta.dados.Extrato
import app.corridacerta.dados.PARTICULAR
import app.corridacerta.dados.PLATAFORMAS
import app.corridacerta.dados.Periodo
import app.corridacerta.dados.Sinal
import app.corridacerta.dados.Veiculo
import app.corridacerta.dados.paraExtrato
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoInfo
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.EstadoVazio
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.componentes.Sobrelinha
import app.corridacerta.ui.componentes.TopicoInfo
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.telas.combustivel.RAIO_BUSCA_M
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import app.corridacerta.ui.tema.Corrida as Tema
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.plural
import app.corridacerta.util.reais
import app.corridacerta.util.reaisInteiros
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val ptBR = Locale.forLanguageTag("pt-BR")

val INFO_EXTRATO = listOf(
    TopicoInfo("Sobrou no bolso", "O que você recebeu menos o custo do veículo pelos km rodados (corrida + caminho até o embarque). O custo por km vem do seu veículo, em Perfil › Configuração."),
    TopicoInfo("O sinal de cada corrida", "Círculo: compensou, pagou pelo menos a sua regra por km. Quadrado: ficou perto, até 15% abaixo. Triângulo: não compensou."),
    TopicoInfo("De onde vêm as corridas", "À mão, sempre. No Pro, também pela tela (o sinal da oferta), pelos avisos das plataformas e importando o extrato. Veja em Perfil › Configuração › Registro de corridas."),
    TopicoInfo("Guardado na conta", "O extrato fica na sua conta e volta se você trocar de celular."),
)

private sealed interface Tela {
    data object Extrato : Tela
    data class Registrar(val existente: Corrida?, val detectada: app.corridacerta.dados.Detectada? = null) : Tela
}

/** O que a tela aberta precisa para voltar depois de girar ou trocar de aba. */
@kotlinx.serialization.Serializable
private data class TelaGuardada(val existente: Corrida? = null, val detectada: app.corridacerta.dados.Detectada? = null)

private val jsonTela = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

/** Extrato vira "", Registrar vira o JSON da corrida em edição. */
private val SalvarTela = Saver<Tela, String>(
    save = { t ->
        when (t) {
            Tela.Extrato -> ""
            is Tela.Registrar -> jsonTela.encodeToString(TelaGuardada.serializer(), TelaGuardada(t.existente, t.detectada))
        }
    },
    restore = { s ->
        if (s.isEmpty()) Tela.Extrato
        else runCatching { jsonTela.decodeFromString(TelaGuardada.serializer(), s) }.getOrNull()
            ?.let { Tela.Registrar(it.existente, it.detectada) } ?: Tela.Extrato
    },
)

/**
 * Corridas: o **extrato** (DESIGN.md: dinheiro e histórico). Quanto sobrou no
 * topo, corridas por dia com o sinal de cada uma e o botão fixo de registrar.
 */
@Composable
fun TelaCorridas(dep: Dependencias) {
    val v = remember { dep.veiculos.ler() ?: Veiculo() }
    var tela by rememberSaveable(stateSaver = SalvarTela) { mutableStateOf<Tela>(Tela.Extrato) }
    var mediaPostos by remember { mutableStateOf<Double?>(null) }
    var buscandoMedia by remember { mutableStateOf(true) }
    LaunchedEffect(v.combustivel) { buscandoMedia = true; mediaPostos = mediaDosPostos(dep, v.combustivel); buscandoMedia = false }
    val contexto = androidx.compose.ui.platform.LocalContext.current
    // enquanto o preço médio dos postos chega, vale o último custo por km (o total não pula)
    val custoKm = Custo.paraExtrato(v, mediaPostos) ?: (if (buscandoMedia) app.corridacerta.tela.ultimoCustoKm(contexto) else null)
    LaunchedEffect(custoKm) { custoKm?.let { app.corridacerta.tela.guardarCustoKm(contexto, it) } }
    var recarregar by remember { mutableIntStateOf(0) }

    when (val t = tela) {
        Tela.Extrato -> Extrato(dep, v, custoKm, recarregar, aoRegistrar = { tela = Tela.Registrar(it) }, aoCompletar = { tela = Tela.Registrar(null, it) })
        is Tela.Registrar -> {
            BackHandler { tela = Tela.Extrato }
            RegistrarCorrida(dep, v, custoKm, t.existente, t.detectada, aoSair = { tela = Tela.Extrato }) { recarregar++; tela = Tela.Extrato }
        }
    }
}

suspend fun mediaDosPostos(dep: Dependencias, combustivel: String): Double? = if (!app.corridacerta.dados.Energias.de(combustivel).temPosto) null else runCatching {
    val onde = dep.localizacao.atual() ?: return@runCatching null
    Custo.mediana(dep.api.perto(onde.lat, onde.lng, RAIO_BUSCA_M, combustivel, "price").mapNotNull { it.prices[combustivel]?.price })
}.getOrNull()

@Composable
private fun Extrato(dep: Dependencias, v: Veiculo, custoKm: Double?, recarregar: Int, aoRegistrar: (Corrida?) -> Unit, aoCompletar: (app.corridacerta.dados.Detectada) -> Unit) {
    val escopo = rememberCoroutineScope()
    var aConferir by remember { mutableStateOf(dep.detectadas.ler()) }
    var atualizar by remember { mutableIntStateOf(0) }
    // corridas lidas enquanto o app estava fechado aparecem ao voltar
    val ciclo = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(ciclo) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) aConferir = dep.detectadas.ler() }
        ciclo.lifecycle.addObserver(obs)
        onDispose { ciclo.lifecycle.removeObserver(obs) }
    }
    val c = Tema.cores
    val fuso = ZoneId.systemDefault()
    var periodo by rememberSaveable { mutableStateOf(Periodo.Hoje) }
    var corridas by remember { mutableStateOf<List<Corrida>?>(null) }
    // de qual período é a lista na tela: trocou o período, a lista velha sai
    var carregadoDe by remember { mutableStateOf<Periodo?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    var tentativa by remember { mutableIntStateOf(0) }

    LaunchedEffect(periodo, recarregar, tentativa, atualizar) {
        erro = null
        if (carregadoDe != periodo) corridas = null
        val (de, ate) = Extrato.intervalo(periodo, Instant.now(), fuso)
        try {
            corridas = dep.api.corridas(dep.conta.garantirToken(), de.toString(), ate.toString())
            carregadoDe = periodo
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            erro = mensagemDeErro(e)
        }
    }

    val custo = custoKm ?: 0.0
    val lista = corridas.orEmpty()
    val r = Extrato.resumo(lista, custo)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e3, bottom = Espaco.e2),
            verticalArrangement = Arrangement.spacedBy(Espaco.e3),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Sobrelinha("Corridas · ${rotuloPeriodo(periodo)}", Modifier.weight(1f))
                    BotaoInfo("Extrato de corridas", INFO_EXTRATO)
                }
                BasicText(if (custoKm != null) "Sobrou no bolso" else "Recebido", style = Tipos.corpo.copy(color = c.tinta2))
                BasicText(
                    buildAnnotatedString { append(reais(if (custoKm != null) r.sobra else r.recebido)); withStyle(SpanStyle(color = c.acaoTinta)) { append(".") } },
                    style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t5),
                    modifier = Modifier.semantics { heading() },
                )
                if (custoKm != null) {
                    BasicText("${reais(r.recebido)} recebidos − ${reais(r.custo)} de custo do veículo", style = Tipos.corpo.copy(color = c.tinta2))
                }
            }
            if (custoKm == null) Aviso("Configure seu veículo em Perfil › Configuração para o app descontar o custo e mostrar quanto sobra.")

            if (aConferir.isNotEmpty()) {
                AConferir(aConferir, custoKm, v.minimoPorKm,
                    aoConfirmar = { d ->
                        escopo.launch {
                            try {
                                dep.api.salvarCorrida(dep.conta.garantirToken(), d.comoCorrida())
                                dep.detectadas.remover(d.id)
                                aConferir = dep.detectadas.ler()
                                atualizar++
                            } catch (e: Exception) {
                                erro = mensagemDeErro(e)
                            }
                        }
                    },
                    aoCompletar = aoCompletar,
                    aoDescartar = { d -> dep.detectadas.remover(d.id); aConferir = dep.detectadas.ler() },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                Periodo.entries.forEach { p -> Pilula(p.rotulo, p == periodo) { periodo = p } }
            }

            Row(Modifier.fillMaxWidth().border(1.dp, c.linha, Raio.controle).background(c.superficie, Raio.controle)) {
                Numero("Por km", r.recebidoPorKm?.let(::reais) ?: "—", "recebido", Modifier.weight(1f))
                Divisor()
                Numero("Por hora", r.sobraPorHora?.let(::reaisInteiros) ?: "—", if (custoKm != null) "que sobrou" else "recebido", Modifier.weight(1f))
                Divisor()
                Numero("Corridas", "${r.quantidade}", "no período", Modifier.weight(1f))
            }

            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                erro?.let { e ->
                    Aviso(e, cor = c.erro)
                    BotaoLinha("Tentar de novo", { tentativa++ }, Modifier.fillMaxWidth().padding(top = Espaco.e1))
                }
            }

            when {
                corridas == null && erro == null -> BasicText("Abrindo seu extrato…", style = Tipos.corpo.copy(color = c.tinta2))
                corridas != null && lista.isEmpty() -> EstadoVazio(
                    Icones.carro,
                    if (periodo == Periodo.Hoje) "Nenhuma corrida hoje" else "Nenhuma corrida no período",
                    "Registre a próxima corrida para ver quanto sobrou dela e o sinal.",
                )
                else -> Extrato.porDia(lista, fuso).forEach { (dia, doDia) ->
                    Column {
                        Row(
                            Modifier.fillMaxWidth().drawBehind { drawLine(c.tinta, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx()) }.padding(bottom = Espaco.e1),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            BasicText(nomeDoDia(dia, fuso).uppercase(), Modifier.weight(1f).semantics { heading() }, style = Tipos.rotulo.copy(color = c.tinta3))
                            BasicText(
                                buildAnnotatedString {
                                    append(if (custoKm != null) "sobrou " else "recebeu ")
                                    withStyle(SpanStyle(color = c.tinta, fontWeight = FontWeight.Bold)) {
                                        append(reais(if (custoKm != null) Extrato.resumo(doDia, custo).sobra else doDia.sumOf { it.amount }))
                                    }
                                },
                                style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo),
                            )
                        }
                        doDia.forEach { corrida -> LinhaCorrida(corrida, custoKm, v.minimoPorKm) { aoRegistrar(corrida) } }
                    }
                }
            }

            if (lista.isNotEmpty()) Legenda(v.minimoPorKm)
        }
        Box(Modifier.fillMaxWidth().background(c.fundo).drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(horizontal = Espaco.e2, vertical = Espaco.e1)) {
            BotaoAcao("+ Registrar corrida", { aoRegistrar(null) })
        }
    }
}

/** Corridas lidas dos avisos: só entram no extrato quando a pessoa confirma. */
@Composable
private fun AConferir(
    lista: List<app.corridacerta.dados.Detectada>,
    custoKm: Double?,
    minimo: Double,
    aoConfirmar: (app.corridacerta.dados.Detectada) -> Unit,
    aoCompletar: (app.corridacerta.dados.Detectada) -> Unit,
    aoDescartar: (app.corridacerta.dados.Detectada) -> Unit,
) {
    val c = Tema.cores
    Column(
        Modifier.fillMaxWidth().border(1.5.dp, c.acaoBorda, Raio.card).background(c.superficie, Raio.card).padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        BasicText(
            "A conferir · ${plural(lista.size, "corrida lida", "corridas lidas")}".uppercase(),
            style = Tipos.rotulo.copy(color = c.acaoTinta),
            modifier = Modifier.semantics { heading() },
        )
        lista.sortedByDescending { it.em }.forEach { d ->
            val hora = runCatching { DateTimeFormatter.ofPattern("dd/MM HH:mm", ptBR).withZone(ZoneId.systemDefault()).format(Instant.parse(d.em)) }.getOrDefault("")
            Column(
                Modifier.fillMaxWidth().drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = Espaco.e1),
                verticalArrangement = Arrangement.spacedBy(Espaco.meio),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                    if (d.km != null) FormaDoSinal(Extrato.sinal(d.comoCorrida(), minimo), 16.dp)
                    Column(Modifier.weight(1f)) {
                        BasicText("$hora · ${d.plataforma}", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
                        BasicText(
                            if (d.km != null) detalhe(d.comoCorrida()) else "Falta o km da corrida",
                            style = Tipos.corpo.copy(color = if (d.km != null) c.tinta2 else c.erro),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        BasicText(reais(d.valor), style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1))
                        if (d.km != null && custoKm != null) BasicText("sobra ${reais(Extrato.sobra(d.comoCorrida(), custoKm))}", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
                    }
                }
                BasicText(if (d.origem == "importada") d.trecho else "“${d.trecho}”", style = Tipos.corpo.copy(color = c.tinta2))
                Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                    if (d.km != null) BotaoLinha("Confirmar", { aoConfirmar(d) }, Modifier.weight(1f))
                    BotaoLinha(if (d.km != null) "Corrigir" else "Completar km", { aoCompletar(d) }, Modifier.weight(1f))
                    BotaoLinha("Descartar", { aoDescartar(d) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LinhaCorrida(corrida: Corrida, custoKm: Double?, minimo: Double, aoTocar: () -> Unit) {
    val c = Tema.cores
    val sinal = Extrato.sinal(corrida, minimo)
    val hora = runCatching { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.parse(corrida.startedAt)) }.getOrDefault("")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .drawBehind { drawLine(c.linha, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .clickable(role = Role.Button, onClickLabel = "Corrigir corrida", onClick = aoTocar)
            .padding(vertical = Espaco.e2)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        FormaDoSinal(sinal, 16.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e1), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BasicText("$hora · ${corrida.platform}", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
                BasicText(
                    rotuloOrigem(corrida.origin),
                    style = Tipos.rotulo.copy(color = c.tinta2, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.border(1.dp, c.linhaForte, Raio.pilula).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            BasicText(detalhe(corrida), style = Tipos.corpo.copy(color = c.tinta2))
        }
        Column(horizontalAlignment = Alignment.End) {
            BasicText(reais(if (custoKm != null) Extrato.sobra(corrida, custoKm) else corrida.amount), style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1))
            if (custoKm != null) BasicText("de ${reais(corrida.amount)}", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
        }
    }
}

/** Círculo, quadrado ou triângulo: a forma muda junto com a cor (DESIGN.md). */
@Composable
fun FormaDoSinal(sinal: Sinal, tamanho: Dp) {
    // os ícones do design: cor e forma juntas, para quem não distingue cores
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(iconeDoSinal(sinal)),
        contentDescription = sinal.rotulo,
        modifier = Modifier.size(tamanho),
    )
}

@Composable
private fun Legenda(minimo: Double) {
    val c = Tema.cores
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e2), verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            Sinal.entries.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                    FormaDoSinal(s, 12.dp)
                    BasicText(s.rotulo, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
                }
            }
        }
        BasicText("Sua regra: corrida boa paga ${reais(minimo)} por km", style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.rotulo))
    }
}

@Composable
internal fun Numero(rotulo: String, valor: String, legenda: String, modifier: Modifier) {
    val c = Tema.cores
    Column(modifier.padding(start = Espaco.e2, end = Espaco.e1, top = Espaco.e1, bottom = Espaco.e1), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BasicText(rotulo.uppercase(), style = Tipos.rotulo.copy(color = c.tinta3), maxLines = 1)
        BasicText(valor, style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t2), maxLines = 1)
        BasicText(legenda, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo), maxLines = 1)
    }
}

@Composable
internal fun Divisor() {
    val c = Tema.cores
    Box(Modifier.width(1.dp).heightIn(min = 72.dp).background(c.linha))
}

@Composable
internal fun Pilula(texto: String, ativa: Boolean, aoTocar: () -> Unit) {
    val c = Tema.cores
    Box(
        Modifier.heightIn(min = Espaco.alvo)
            .background(if (ativa) c.tinta else c.superficie, Raio.pilula)
            .border(1.dp, if (ativa) c.tinta else c.linhaForte, Raio.pilula)
            .selectable(selected = ativa, role = Role.RadioButton, onClick = aoTocar)
            .padding(horizontal = Espaco.e2),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(texto, style = Tipos.corpo.copy(color = if (ativa) c.fundo else c.tinta2, fontWeight = if (ativa) FontWeight.SemiBold else FontWeight.Medium))
    }
}

/* ---------------- registrar ---------------- */

@Composable
private fun RegistrarCorrida(dep: Dependencias, v: Veiculo, custoKm: Double?, existente: Corrida?, detectada: app.corridacerta.dados.Detectada?, aoSair: () -> Unit, aoSalvo: () -> Unit) {
    val c = Tema.cores
    val escopo = rememberCoroutineScope()
    val opcoes = (listOfNotNull(detectada?.plataforma) + v.plataformas.ifEmpty { PLATAFORMAS.take(2) } + PARTICULAR + "Outra").distinct()
    // o que a pessoa digitou volta depois de girar a tela ou trocar de aba
    var plataforma by rememberSaveable { mutableStateOf(existente?.platform ?: detectada?.plataforma ?: opcoes.first()) }
    var valor by rememberSaveable { mutableStateOf(existente?.amount ?: detectada?.valor) }
    var km by rememberSaveable { mutableStateOf(existente?.distanceKm ?: detectada?.km) }
    var embarque by rememberSaveable { mutableStateOf(existente?.pickupKm) }
    var minutos by rememberSaveable { mutableStateOf((existente?.minutes ?: detectada?.minutos)?.toDouble()) }
    var enviando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var confirmarApagar by rememberSaveable { mutableStateOf(false) }
    // muda quando o trajeto A→B preenche os campos, para eles mostrarem o valor novo
    var versaoCampos by rememberSaveable { mutableIntStateOf(0) }
    val agora = rememberSaveable { Instant.now().toString() }
    val inicio = existente?.startedAt ?: detectada?.em ?: agora
    val horaTexto = runCatching { DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm", ptBR).withZone(ZoneId.systemDefault()).format(Instant.parse(inicio)) }.getOrDefault("")

    val rascunho = if ((valor ?: 0.0) > 0 && km != null) {
        Corrida(existente?.id ?: "", inicio, plataforma, valor!!, km!!, embarque ?: 0.0, minutos?.toInt(), existente?.origin ?: if (detectada != null) "notificacao" else "manual")
    } else null

    fun salvar() {
        val r = rascunho ?: return
        escopo.launch {
            enviando = true
            erro = null
            try {
                dep.api.salvarCorrida(dep.conta.garantirToken(), r.copy(id = existente?.id ?: detectada?.id ?: UUID.randomUUID().toString()))
                detectada?.let { dep.detectadas.remover(it.id) }
                aoSalvo()
            } catch (e: Exception) {
                erro = mensagemDeErro(e)
            } finally {
                enviando = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.fechar, "Fechar sem salvar", aoSair)
        Moldura(
            when { existente != null -> "Corrigir corrida · $horaTexto"; detectada != null -> "Corrida lida do aviso · $horaTexto"; else -> "Registrar corrida · $horaTexto" },
            "Quanto você recebeu", "",
            fim = "?",
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e1), verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            opcoes.forEach { p -> Pilula(p, p == plataforma) { plataforma = p } }
        }
        if (plataforma == PARTICULAR && existente == null) {
            TrajetoParticular(dep) { t ->
                km = t.km
                embarque = embarque ?: 0.0
                t.minutos?.let { minutos = it.toDouble() }
                versaoCampos++
            }
        }
        Column(
            Modifier.fillMaxWidth().background(c.rebaixo, Raio.card).border(1.dp, c.linha, Raio.card).padding(vertical = Espaco.e3, horizontal = Espaco.e2),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Espaco.e1),
        ) {
            BasicText("Valor da corrida".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                BasicText("R$", style = Tipos.numero.copy(color = c.tinta2, fontSize = Escala.t2))
                CampoDecimal(valor, 2, "Valor da corrida em reais", Tipos.numero.copy(color = c.tinta, fontSize = Escala.t5), Modifier, ajustarLargura = true) { valor = it }
            }
            BasicText(if (plataforma == PARTICULAR) "o que o cliente pagou para você" else "o que caiu para você, já sem a taxa da plataforma", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
        }
        androidx.compose.runtime.key(versaoCampos) {
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                CampoPequeno("Km da corrida", km, 1, Modifier.weight(1f)) { km = it }
                CampoPequeno("Até o embarque", embarque, 1, Modifier.weight(1f)) { embarque = it }
                CampoPequeno("Minutos", minutos, 0, Modifier.weight(1f)) { minutos = it }
            }
        }

        if (rascunho != null) {
            val sinal = Extrato.sinal(rascunho, v.minimoPorKm)
            Column(
                Modifier.fillMaxWidth().border(1.dp, c.linhaForte, Raio.card).background(c.superficie, Raio.card).padding(Espaco.e2)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(Espaco.e1),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                    FormaDoSinal(sinal, 28.dp)
                    BasicText(
                        buildAnnotatedString { append(sinal.rotulo); withStyle(SpanStyle(color = c.acaoTinta)) { append(".") } },
                        style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t3),
                    )
                }
                LinhaConta("Recebeu", reais(rascunho.amount), null)
                if (custoKm != null) {
                    LinhaConta("Custo do veículo", "− ${reais(Extrato.custo(rascunho, custoKm))}", "${numero(rascunho.kmTotal, 1)} km × ${reais(custoKm)}")
                    LinhaConta("Sobrou", reais(Extrato.sobra(rascunho, custoKm)), null, forte = true)
                }
                BasicText(
                    (Extrato.recebidoPorKm(rascunho)?.let { "${reais(it)} recebidos por km · " } ?: "") + "sua regra é ${reais(v.minimoPorKm)}",
                    style = Tipos.corpo.copy(color = c.tinta2),
                )
            }
        }

        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { erro?.let { Aviso(it, cor = c.erro) } }
        when {
            enviando -> BotaoLinha("Salvando…", {}, Modifier.fillMaxWidth(), enabled = false)
            rascunho != null -> BotaoAcao(if (existente != null) "Salvar correção" else "Salvar no extrato", ::salvar)
            else -> BotaoLinha("Preencha o valor e os km", {}, Modifier.fillMaxWidth(), enabled = false)
        }
        if (existente != null) {
            if (!confirmarApagar) {
                Box(Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).clickable(role = Role.Button) { confirmarApagar = true }, contentAlignment = Alignment.Center) {
                    BasicText("Apagar corrida", style = Tipos.corpo.copy(color = c.erro, fontWeight = FontWeight.SemiBold))
                }
            } else {
                Aviso("Apagar esta corrida do extrato?", cor = c.erro)
                Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                    BotaoLinha("Cancelar", { confirmarApagar = false }, Modifier.weight(1f))
                    BotaoLinha("Apagar", {
                        escopo.launch {
                            try {
                                dep.api.apagarCorrida(dep.conta.garantirToken(), existente.id)
                                aoSalvo()
                            } catch (e: Exception) {
                                erro = mensagemDeErro(e)
                            }
                        }
                    }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LinhaConta(rotulo: String, valor: String, detalhe: String?, forte: Boolean = false) {
    val c = Tema.cores
    Row(
        Modifier.fillMaxWidth().then(if (forte) Modifier.drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = Espaco.e1) else Modifier),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(rotulo, style = Tipos.corpo.copy(color = if (forte) c.tinta else c.tinta2, fontWeight = if (forte) FontWeight.Bold else FontWeight.Normal))
            detalhe?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo)) }
        }
        BasicText(valor, style = Tipos.numero.copy(color = c.tinta, fontSize = if (forte) Escala.t2 else Escala.t1))
    }
}

@Composable
private fun CampoPequeno(rotulo: String, valor: Double?, casas: Int, modifier: Modifier, aoMudar: (Double?) -> Unit) {
    val c = Tema.cores
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo, textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(horizontal = Espaco.e1),
            contentAlignment = Alignment.Center,
        ) { CampoDecimal(valor, casas, rotulo, Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1, textAlign = androidx.compose.ui.text.style.TextAlign.Center), Modifier.fillMaxWidth(), aoMudar = aoMudar) }
    }
}

/** Número com vírgula: guarda o texto digitado e avisa o valor lido (vazio = null). */
@Composable
internal fun CampoDecimal(valor: Double?, casas: Int, descricao: String, estilo: androidx.compose.ui.text.TextStyle, modifier: Modifier, ajustarLargura: Boolean = false, aoMudar: (Double?) -> Unit) {
    val c = Tema.cores
    val medidor = androidx.compose.ui.text.rememberTextMeasurer()
    val densidade = androidx.compose.ui.platform.LocalDensity.current
    // campo de dinheiro em destaque: digita como na maquininha (a vírgula fica parada)
    if (ajustarLargura) {
        var digitos by remember { mutableStateOf(app.corridacerta.util.Maquininha.digitosDe(valor, casas)) }
        val mostrado = app.corridacerta.util.Maquininha.formatar(digitos, casas)
        BasicTextField(
            value = androidx.compose.ui.text.input.TextFieldValue(mostrado, androidx.compose.ui.text.TextRange(mostrado.length)),
            onValueChange = { novo ->
                digitos = app.corridacerta.util.Maquininha.mudar(digitos, mostrado, novo.text)
                aoMudar(app.corridacerta.util.Maquininha.valor(digitos, casas))
            },
            singleLine = true,
            textStyle = estilo,
            cursorBrush = SolidColor(c.tinta),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = modifier
                .width(with(densidade) { medidor.measure(mostrado.ifEmpty { VAZIO_VALOR }, estilo).size.width.toDp() } + 4.dp)
                .semantics { contentDescription = descricao },
            decorationBox = { campo ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (mostrado.isEmpty()) BasicText(VAZIO_VALOR, style = estilo.copy(color = c.tinta3))
                    campo()
                }
            },
        )
        return
    }
    var texto by remember { mutableStateOf(valor?.let { if (casas == 0) it.toLong().toString() else DecimalFormat("0." + "#".repeat(casas), DecimalFormatSymbols(ptBR)).format(it) } ?: "") }
    BasicTextField(
        value = texto,
        onValueChange = { novo ->
            val limpo = novo.filter { it.isDigit() || it == ',' || it == '.' }.replace('.', ',').take(9)
            if (casas == 0 && limpo.contains(',')) return@BasicTextField
            if (limpo.count { it == ',' } > 1) return@BasicTextField
            texto = limpo
            aoMudar(limpo.replace(',', '.').trimEnd('.').toDoubleOrNull())
        },
        singleLine = true,
        textStyle = estilo,
        cursorBrush = SolidColor(c.tinta),
        keyboardOptions = KeyboardOptions(keyboardType = if (casas == 0) KeyboardType.Number else KeyboardType.Decimal),
        modifier = modifier
            .then(if (ajustarLargura) Modifier.width(with(densidade) { medidor.measure(texto.ifEmpty { VAZIO_VALOR }, estilo).size.width.toDp() } + 4.dp) else Modifier)
            .semantics { contentDescription = descricao },
        decorationBox = { campo ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (ajustarLargura && texto.isEmpty()) BasicText(VAZIO_VALOR, style = estilo.copy(color = c.tinta3))
                campo()
            }
        },
    )
}

/** O que o campo do valor mostra vazio (e a largura que ele ocupa). */
private const val VAZIO_VALOR = "0,00"

/* ---------------- textos ---------------- */

internal fun rotuloPeriodo(p: Periodo) = when (p) {
    Periodo.Hoje -> "hoje, " + DateTimeFormatter.ofPattern("EEE dd/MM", ptBR).format(LocalDate.now()).replace(".", "")
    Periodo.Semana -> "esta semana"
    Periodo.Mes -> DateTimeFormatter.ofPattern("MMMM", ptBR).format(LocalDate.now())
}

internal fun nomeDoDia(dia: LocalDate, fuso: ZoneId): String {
    val hoje = LocalDate.now(fuso)
    val data = DateTimeFormatter.ofPattern("EEE dd/MM", ptBR).format(dia).replace(".", "")
    return when (dia) {
        hoje -> "Hoje · $data"
        hoje.minusDays(1) -> "Ontem · $data"
        else -> data.replaceFirstChar { it.titlecase(ptBR) }
    }
}

internal fun rotuloOrigem(origem: String) = when (origem) {
    "tela" -> "pela tela"
    "notificacao" -> "notificação"
    "importada" -> "importada"
    else -> "à mão"
}

private fun detalhe(c: Corrida): String = buildList {
    add("${numero(c.distanceKm, 1)} km")
    if (c.pickupKm > 0) add("+ ${numero(c.pickupKm, 1)} até o embarque")
}.joinToString(" ") + (c.minutes?.takeIf { it > 0 }?.let { " · " + plural(it, "min", "min") } ?: "")

private fun numero(v: Double, casas: Int) = DecimalFormat(if (casas == 0) "#,##0" else "#,##0." + "0".repeat(casas), DecimalFormatSymbols(ptBR)).format(v)

private fun Int.sp() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)
