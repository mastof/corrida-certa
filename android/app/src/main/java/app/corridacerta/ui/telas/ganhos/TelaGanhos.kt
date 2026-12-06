package app.corridacerta.ui.telas.ganhos

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.Corrida
import app.corridacerta.dados.Custo
import app.corridacerta.dados.Extrato
import app.corridacerta.dados.Ganhos
import app.corridacerta.dados.Periodo
import app.corridacerta.dados.Veiculo
import app.corridacerta.dados.paraExtrato
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoInfo
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.EstadoVazio
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Sobrelinha
import app.corridacerta.ui.componentes.TopicoInfo
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import app.corridacerta.ui.telas.corridas.CampoDecimal
import app.corridacerta.ui.telas.corridas.Divisor
import app.corridacerta.ui.telas.corridas.Numero
import app.corridacerta.ui.telas.corridas.Pilula
import app.corridacerta.ui.telas.corridas.mediaDosPostos
import app.corridacerta.ui.telas.corridas.rotuloPeriodo
import app.corridacerta.ui.tema.Corrida as Tema
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.inteiro
import app.corridacerta.util.plural
import app.corridacerta.util.reais
import app.corridacerta.util.reaisInteiros
import app.corridacerta.dados.Pro
import app.corridacerta.dados.RecursoPro
import app.corridacerta.ui.telas.pro.PedidoPro
import app.corridacerta.ui.telas.pro.SeloPro
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val INFO_GANHOS = listOf(
    TopicoInfo("Lucro líquido", "É o que sobra das corridas depois do custo do veículo por km (combustível, manutenção e, se você preencheu, os custos do mês). O valor vem do seu extrato de corridas."),
    TopicoInfo("Meta", "A meta é em lucro líquido, não no que a plataforma pagou: assim ela já desconta o carro. Pode ser por dia, por semana ou por mês."),
    TopicoInfo("Turno", "Toque em \"Começar turno\" quando ficar online e em \"Encerrar\" quando parar. O app soma as horas e mostra quanto sobrou por hora online, contando o tempo esperando chamada. Os turnos ficam só no seu celular."),
    TopicoInfo("Planilha", "\"Exportar o mês\" salva um arquivo .csv com cada corrida, o custo e o que sobrou. Abre no Excel e no Google Planilhas."),
)

/**
 * Ganhos e metas (M-C): quanto lucrou de verdade no período, quanto falta
 * para a meta, de qual plataforma veio e quanto sobra por hora online.
 */
@Composable
fun TelaGanhos(dep: Dependencias) {
    val c = Tema.cores
    val contexto = LocalContext.current
    // lido na composição: recompõe quando o Pro muda (compra, fim)
    val proEstado by app.corridacerta.dados.Pro.estado.collectAsState()
    val proAtivo = remember(proEstado) { app.corridacerta.dados.Pro.ativo(contexto) }
    // metas separadas e turnos são do Pro (ESCOPO M-E)
    val metasLiberadas = remember(proEstado) { Pro.libera(contexto, RecursoPro.Metas) }
    val escopo = rememberCoroutineScope()
    val fuso = ZoneId.systemDefault()
    var v by remember { mutableStateOf(dep.veiculos.ler() ?: Veiculo()) }
    var mediaPostos by remember { mutableStateOf<Double?>(null) }
    var buscandoMedia by remember { mutableStateOf(true) }
    LaunchedEffect(v.combustivel) { buscandoMedia = true; mediaPostos = mediaDosPostos(dep, v.combustivel); buscandoMedia = false }
    // enquanto o preço médio dos postos chega, vale o último custo por km: o número não pula de "Recebido" para "Lucro"
    val custoKm = Custo.paraExtrato(v, mediaPostos) ?: (if (buscandoMedia) app.corridacerta.tela.ultimoCustoKm(contexto) else null)
    LaunchedEffect(custoKm) { custoKm?.let { app.corridacerta.tela.guardarCustoKm(contexto, it) } }
    val custo = custoKm ?: 0.0

    var periodo by rememberSaveable { mutableStateOf(Periodo.Semana) }
    var corridas by remember { mutableStateOf<List<Corrida>?>(null) }
    // de qual intervalo é a lista na tela: mudou o período, a lista velha sai
    var carregadoDe by remember { mutableStateOf<Pair<Instant, Instant>?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    var tentativa by remember { mutableIntStateOf(0) }
    var editandoMeta by rememberSaveable { mutableStateOf(false) }
    // voltar do sistema fecha a meta, não o app
    BackHandler(enabled = editandoMeta) { editandoMeta = false }
    var aviso by remember { mutableStateOf<String?>(null) }

    // turno: relógio anda de 30 em 30 s enquanto há um aberto
    var turnos by remember { mutableStateOf(dep.turnos.ler()) }
    var agora by remember { mutableStateOf(Instant.now()) }
    val aberto = turnos.lastOrNull { it.fim == null }
    LaunchedEffect(aberto) { while (aberto != null) { agora = Instant.now(); delay(30_000) } }

    // uma busca cobre o período escolhido e o da meta (a semana pode começar no mês anterior)
    val doPeriodo = Extrato.intervalo(periodo, agora, fuso)
    // a meta mostrada é a do período escolhido (dia, semana ou mês)
    val daMeta = doPeriodo
    val de = minOf(doPeriodo.first, daMeta.first)
    val ate = maxOf(doPeriodo.second, daMeta.second)
    LaunchedEffect(de, ate, tentativa) {
        erro = null
        if (carregadoDe != de to ate) corridas = null
        try {
            corridas = dep.api.corridas(dep.conta.garantirToken(), de.toString(), ate.toString())
            carregadoDe = de to ate
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            erro = mensagemDeErro(e)
        }
    }

    fun dentro(lista: List<Corrida>, faixa: Pair<Instant, Instant>) = lista.filter { cr ->
        runCatching { Instant.parse(cr.startedAt) }.getOrNull()?.let { !it.isBefore(faixa.first) && it.isBefore(faixa.second) } == true
    }
    val todas = corridas.orEmpty()
    val lista = dentro(todas, doPeriodo)
    val r = Extrato.resumo(lista, custo)
    val metas = app.corridacerta.dados.Metas.de(v, metasLiberadas)
    val meta = Ganhos.meta(metas.de(periodo), Extrato.resumo(dentro(todas, daMeta), custo).sobra)
    val minutosOnline = Ganhos.minutosOnline(turnos, doPeriodo.first, doPeriodo.second, agora)
    val plataformas = Ganhos.porPlataforma(lista, custo)

    // planilha do mês: a pessoa escolhe onde salvar (sem permissão de arquivos)
    val salvarCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        escopo.launch {
            aviso = try {
                val (mDe, mAte) = Extrato.intervalo(Periodo.Mes, Instant.now(), fuso)
                val doMes = dep.api.corridas(dep.conta.garantirToken(), mDe.toString(), mAte.toString())
                contexto.contentResolver.openOutputStream(uri)?.use { it.write((Char(0xFEFF).toString() + Ganhos.csv(doMes, custo, fuso)).toByteArray()) }
                "Planilha salva com ${plural(doMes.size, "corrida", "corridas")}."
            } catch (e: Exception) {
                mensagemDeErro(e)
            }
        }
    }

    // PDF do mês: mesmo caminho da planilha, desenhado pelo PdfMes
    val salvarPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        escopo.launch {
            aviso = try {
                val mes = java.time.YearMonth.now(fuso)
                val (mDe, mAte) = Extrato.intervalo(Periodo.Mes, Instant.now(), fuso)
                val doMes = dep.api.corridas(dep.conta.garantirToken(), mDe.toString(), mAte.toString())
                val rel = app.corridacerta.dados.Relatorio.montar(doMes, custoKm, dep.turnos.ler(), mes, fuso, metas.mes, Periodo.Mes)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contexto.contentResolver.openOutputStream(uri)?.use { PdfMes.escrever(contexto, rel, fuso, it) }
                }
                "PDF salvo com ${plural(doMes.size, "corrida", "corridas")}."
            } catch (e: Exception) {
                mensagemDeErro(e)
            }
        }
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e3, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Sobrelinha("Ganhos · ${rotuloPeriodo(periodo)}", Modifier.weight(1f))
                BotaoInfo("Ganhos e metas", INFO_GANHOS)
            }
            BasicText(if (custoKm != null) "Lucro líquido" else "Recebido", style = Tipos.corpo.copy(color = c.tinta2))
            BasicText(
                buildAnnotatedString { append(reais(if (custoKm != null) r.sobra else r.recebido)); withStyle(SpanStyle(color = c.acaoTinta)) { append(".") } },
                style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t5),
                modifier = Modifier.semantics { heading() },
            )
            if (custoKm != null) BasicText("${reais(r.recebido)} recebidos − ${reais(r.custo)} de custo do veículo", style = Tipos.corpo.copy(color = c.tinta2))
        }
        if (custoKm == null) Aviso("Configure seu veículo em Perfil › Configuração para o app descontar o custo e mostrar o lucro de verdade.")

        Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            Periodo.entries.forEach { p -> Pilula(p.rotulo, p == periodo) { periodo = p } }
        }

        if (editandoMeta) {
            EditarMeta(v, metasLiberadas, aoCancelar = { editandoMeta = false }) { novo ->
                v = novo
                dep.veiculos.salvar(novo)
                editandoMeta = false
            }
        } else {
            CartaoMeta(meta, periodo, temAlguma = metas.dia != null || metas.semana != null || metas.mes != null) { editandoMeta = true }
        }

        Turno(
            aberto = aberto?.let { runCatching { Instant.parse(it.inicio) }.getOrNull() },
            agora = agora,
            aoComecar = { PedidoPro.usar(contexto, RecursoPro.Metas) { dep.turnos.iniciar(Instant.now()); turnos = dep.turnos.ler(); agora = Instant.now() } },
            aoEncerrar = { dep.turnos.encerrar(Instant.now()); turnos = dep.turnos.ler(); agora = Instant.now() },
            // sem Pro, "Começar turno" abre o alerta do Pro: não pode ser o amarelo da tela
            destaque = !editandoMeta && metasLiberadas,
            pro = metasLiberadas,
        )

        Row(Modifier.fillMaxWidth().border(1.dp, c.linha, Raio.controle).background(c.superficie, Raio.controle)) {
            Numero("Online", if (minutosOnline > 0) horas(minutosOnline) else "—", "no período", Modifier.weight(1f))
            Divisor()
            Numero("Por hora", Ganhos.sobraPorHoraOnline(if (custoKm != null) r.sobra else r.recebido, minutosOnline)?.let(::reaisInteiros) ?: "—",
                if (custoKm != null) "lucro online" else "recebido", Modifier.weight(1f))
            Divisor()
            Numero("Rodou", "${inteiro(r.kmTotal.toLong())} km", plural(r.quantidade, "corrida", "corridas"), Modifier.weight(1f))
        }

        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            erro?.let { e ->
                Aviso(e, cor = c.erro)
                BotaoLinha("Tentar de novo", { tentativa++ }, Modifier.fillMaxWidth())
            }
        }

        when {
            corridas == null && erro == null -> BasicText("Somando seus ganhos…", style = Tipos.corpo.copy(color = c.tinta2))
            corridas != null && lista.isEmpty() -> EstadoVazio(
                Icones.ganhos,
                if (periodo == Periodo.Hoje) "Nenhuma corrida hoje" else "Nenhuma corrida no período",
                "Registre suas corridas na aba Corridas: o lucro e a meta aparecem aqui.",
            )
            else -> PorPlataforma(plataformas, custoKm != null)
        }

        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            // PDF e planilha são do Pro (ESCOPO M-E)
            BotaoLinha("Relatório do mês (PDF)${if (proAtivo) "" else " · Pro"}", {
                app.corridacerta.ui.telas.pro.PedidoPro.usar(contexto, app.corridacerta.dados.RecursoPro.Relatorios) {
                    salvarPdf.launch(app.corridacerta.dados.Relatorio.nomeDoArquivo(java.time.YearMonth.now(fuso), "pdf"))
                }
            }, Modifier.fillMaxWidth())
            BotaoLinha("Planilha do mês (CSV)${if (proAtivo) "" else " · Pro"}", {
                app.corridacerta.ui.telas.pro.PedidoPro.usar(contexto, app.corridacerta.dados.RecursoPro.Relatorios) {
                    val mes = DateTimeFormatter.ofPattern("yyyy-MM").format(LocalDate.now())
                    salvarCsv.launch("corrida-certa-$mes.csv")
                }
            }, Modifier.fillMaxWidth())
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                aviso?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo)) }
            }
        }
    }
}

@Composable
private fun CartaoMeta(meta: app.corridacerta.dados.SituacaoMeta?, periodo: Periodo, temAlguma: Boolean, aoEditar: () -> Unit) {
    val c = Tema.cores
    Column(
        Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e1),
    ) {
        if (meta == null) {
            BasicText("Meta".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            BasicText(if (temAlguma) "Sem meta ${rotuloMeta(periodo)}" else "Quanto você quer que sobre no bolso?", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
            BasicText(if (temAlguma) "Escreva a meta ${rotuloMeta(periodo)} em \"Valor diferente\"." else "Diga quanto quer por dia: a semana e o mês saem da conta.", style = Tipos.corpo.copy(color = c.tinta2))
            BotaoLinha(if (temAlguma) "Mudar meta" else "Definir meta", aoEditar, Modifier.fillMaxWidth())
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("Meta ${rotuloMeta(periodo)} · ${reais(meta.alvo)}".uppercase(), Modifier.weight(1f), style = Tipos.rotulo.copy(color = c.tinta3))
            Box(Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClick = aoEditar), contentAlignment = Alignment.CenterEnd) {
                BasicText("Mudar", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
            }
        }
        BasicText(
            buildAnnotatedString {
                if (meta.batida) {
                    append("Meta batida")
                    withStyle(SpanStyle(color = c.acaoTinta)) { append(".") }
                } else {
                    append("Faltam ${reais(meta.falta)}")
                    withStyle(SpanStyle(color = c.acaoTinta)) { append(".") }
                }
            },
            style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t3),
        )
        // barra: faixa de estrada que vai se pintando de tinta (o amarelo é do botão)
        val pct = (meta.fracao * 100).toInt()
        Box(
            Modifier.fillMaxWidth().height(12.dp).background(c.rebaixo, Raio.pilula).border(1.dp, c.linha, Raio.pilula)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(meta.fracao.toFloat(), 0f..1f); contentDescription = "$pct% da meta" },
        ) {
            if (meta.fracao > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(meta.fracao.toFloat()).background(if (meta.batida) c.ok else c.tinta, Raio.pilula))
        }
        BasicText(
            if (meta.batida) "Sobrou ${reais(meta.feito)}: ${reais(meta.feito - meta.alvo)} além da meta."
            else "Sobrou ${reais(meta.feito)} até agora · $pct% da meta",
            style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo),
        )
    }
}

@Composable
private fun EditarMeta(v: app.corridacerta.dados.Veiculo, liberadas: Boolean, aoCancelar: () -> Unit, aoSalvar: (app.corridacerta.dados.Veiculo) -> Unit) {
    val c = Tema.cores
    val M = app.corridacerta.dados.Metas
    val atuais = M.de(v, liberadas)
    var dia by rememberSaveable { mutableStateOf(atuais.dia) }
    var dias by rememberSaveable { mutableIntStateOf(v.diasPorSemana) }
    var separadasEscolhidas by rememberSaveable { mutableStateOf(v.metasSeparadas) }
    // sem Pro a chave fica desligada e travada; o que estava salvo continua guardado
    val separadas = separadasEscolhidas && liberadas
    var semana by rememberSaveable { mutableStateOf(atuais.semana) }
    var mes by rememberSaveable { mutableStateOf(atuais.mes) }
    Column(
        Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(2.dp, c.tinta, Raio.card).padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        BasicText("Meta de lucro por dia".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
        Column(
            Modifier.fillMaxWidth().background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(vertical = Espaco.e2),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                BasicText("R$", style = Tipos.numero.copy(color = c.tinta2, fontSize = Escala.t2))
                CampoDecimal(dia, 2, "Meta de lucro por dia em reais", Tipos.numero.copy(color = c.tinta, fontSize = Escala.t4), Modifier, ajustarLargura = true) { dia = it }
            }
            BasicText("que sobra depois do custo do veículo", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
        }
        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BasicText("Dias que você roda por semana", style = Tipos.corpo.copy(color = c.tinta2))
            // os 7 dias numa fileira só: cada um ocupa 1/7 da largura
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..7).forEach { n ->
                    val ativa = n == dias
                    Box(
                        Modifier.weight(1f).heightIn(min = Espaco.alvo)
                            .background(if (ativa) c.tinta else c.superficie, Raio.pilula)
                            .border(1.dp, if (ativa) c.tinta else c.linhaForte, Raio.pilula)
                            .selectable(selected = ativa, role = Role.RadioButton) { dias = n },
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("$n", style = Tipos.corpo.copy(color = if (ativa) c.fundo else c.tinta2, fontWeight = if (ativa) FontWeight.SemiBold else FontWeight.Medium))
                    }
                }
            }
        }
        if (!separadas) {
            // a conta, à vista
            val d = dia
            Column(
                Modifier.fillMaxWidth().background(c.rebaixo, Raio.controle).padding(Espaco.e2),
                verticalArrangement = Arrangement.spacedBy(Espaco.meio),
            ) {
                LinhaMeta("Semana", d?.let { reais(M.semanaDoDia(it, dias)) } ?: "—", d?.let { "${reais(it)} × $dias dias" })
                LinhaMeta("Mês", d?.let { reais(M.mesDoDia(it, dias)) } ?: "—", "semana × 4,3")
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = Espaco.alvo)
                .toggleable(separadas, role = Role.Switch) { novo ->
                    // metas separadas de semana e mês são do Pro: sem ele, a chave abre o alerta
                    if (!liberadas) {
                        PedidoPro.alerta = RecursoPro.Metas
                        return@toggleable
                    }
                    separadasEscolhidas = novo
                    // ao ligar, começa pelos valores da conta
                    if (novo) dia?.let { d -> if (semana == null) semana = M.semanaDoDia(d, dias); if (mes == null) mes = M.mesDoDia(d, dias) }
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
        ) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                BasicText("Valor diferente de meta diária/semanal/mensal", Modifier.weight(1f, fill = false), style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
                if (!liberadas) SeloPro()
            }
            Box(
                Modifier.size(width = 52.dp, height = 32.dp).background(if (separadas) c.tinta else c.rebaixo, Raio.pilula).border(1.dp, if (separadas) c.tinta else c.linhaForte, Raio.pilula).padding(4.dp),
                contentAlignment = if (separadas) Alignment.CenterEnd else Alignment.CenterStart,
            ) { Box(Modifier.size(24.dp).background(if (separadas) c.fundo else c.tinta3, Raio.pilula)) }
        }
        if (separadas) {
            CampoMetaPequeno("Meta da semana", semana) { semana = it }
            CampoMetaPequeno("Meta do mês", mes) { mes = it }
        }
        BotaoAcao("Salvar meta", {
            val base = v.copy(metaDia = dia?.takeIf { it > 0 }, diasPorSemana = dias, metaLucro = null) // a meta antiga (um valor só) vira a diária
            aoSalvar(
                if (!liberadas) base // sem Pro, as metas separadas salvas ficam como estão
                else base.copy(
                    metasSeparadas = separadas,
                    metaSemanaPropria = if (separadas) semana?.takeIf { it > 0 } else null,
                    metaMesPropria = if (separadas) mes?.takeIf { it > 0 } else null,
                ),
            )
        })
        Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BotaoLinha("Cancelar", aoCancelar, Modifier.weight(1f))
            if (atuais.dia != null || atuais.semana != null || atuais.mes != null) {
                BotaoLinha("Tirar a meta", {
                    val semDia = v.copy(metaDia = null, metaLucro = null)
                    aoSalvar(if (!liberadas) semDia else semDia.copy(metasSeparadas = false, metaSemanaPropria = null, metaMesPropria = null))
                }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LinhaMeta(rotulo: String, valor: String, conta: String?) {
    val c = Tema.cores
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta))
            conta?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.rotulo)) }
        }
        BasicText(valor, style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1))
    }
}

@Composable
private fun CampoMetaPequeno(rotulo: String, valor: Double?, aoMudar: (Double?) -> Unit) {
    val c = Tema.cores
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta2))
        Row(
            Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(horizontal = Espaco.e2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espaco.e1),
        ) {
            BasicText("R$", style = Tipos.corpo.copy(color = c.tinta3))
            CampoDecimal(valor, 2, "$rotulo em reais", Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1), Modifier, ajustarLargura = true, aoMudar = aoMudar)
        }
    }
}

@Composable
private fun Turno(aberto: Instant?, agora: Instant, aoComecar: () -> Unit, aoEncerrar: () -> Unit, destaque: Boolean = true, pro: Boolean = true) {
    val c = Tema.cores
    Column(
        Modifier.fillMaxWidth().background(if (aberto != null) c.rebaixo else c.superficie, Raio.card)
            .border(1.dp, if (aberto != null) c.acaoBorda else c.linhaForte, Raio.card).padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText("Turno".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            if (aberto != null) {
                val min = Extrato.minutosEntre(aberto, agora)
                BasicText("Online há ${horas(min)}", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
                BasicText("desde ${DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(aberto)}", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
            } else {
                BasicText("Fora do turno", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
                BasicText("marque quando ficar online", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
            }
        }
        when {
            aberto != null -> BotaoLinha("Encerrar turno", aoEncerrar, Modifier.fillMaxWidth())
            // turno é do Pro: sem ele, botão de linha com o selo, como PDF e planilha
            !pro -> BotaoLinha("Começar turno · Pro", aoComecar, Modifier.fillMaxWidth())
            // com a meta aberta, o amarelo é do "Salvar meta": um bloco amarelo por tela
            !destaque -> BotaoLinha("Começar turno", aoComecar, Modifier.fillMaxWidth())
            else -> BotaoAcao("Começar turno", aoComecar)
        }
    }
}

@Composable
private fun PorPlataforma(lista: List<app.corridacerta.dados.PorPlataforma>, comCusto: Boolean) {
    val c = Tema.cores
    val maior = lista.maxOfOrNull { it.recebido }?.takeIf { it > 0 } ?: 1.0
    Column {
        BasicText(
            "Por plataforma".uppercase(),
            Modifier.fillMaxWidth().drawBehind { drawLine(c.tinta, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx()) }.padding(bottom = Espaco.e1).semantics { heading() },
            style = Tipos.rotulo.copy(color = c.tinta3),
        )
        lista.forEach { p ->
            Column(
                Modifier.fillMaxWidth().drawBehind { drawLine(c.linha, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(vertical = Espaco.e2),
                verticalArrangement = Arrangement.spacedBy(Espaco.meio),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        BasicText(p.plataforma, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
                        BasicText("${plural(p.quantidade, "corrida", "corridas")} · ${reais(p.recebido)} recebidos", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        BasicText(reais(if (comCusto) p.sobra else p.recebido), style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1))
                        BasicText(if (comCusto) "sobrou" else "recebido", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
                    }
                }
                Box(Modifier.fillMaxWidth().height(6.dp).background(c.rebaixo, Raio.pilula)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((p.recebido / maior).toFloat().coerceIn(0.02f, 1f)).background(c.tinta2, Raio.pilula))
                }
            }
        }
    }
}

private fun horas(min: Int): String = if (min < 60) "$min min" else "${min / 60} h" + (min % 60).takeIf { it > 0 }?.let { " ${"%02d".format(Locale.ROOT, it)}" }.orEmpty()

private fun rotuloMeta(p: Periodo) = when (p) { Periodo.Hoje -> "do dia"; Periodo.Semana -> "da semana"; Periodo.Mes -> "do mês" }
private fun rotuloMetaCurto(p: Periodo) = when (p) { Periodo.Hoje -> "Por dia"; Periodo.Semana -> "Por semana"; Periodo.Mes -> "Por mês" }
