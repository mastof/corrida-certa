package app.corridacerta.ui.telas.veiculo

import androidx.compose.runtime.saveable.rememberSaveable
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.corridacerta.dados.Abastecimento
import app.corridacerta.dados.Custo
import app.corridacerta.dados.CustoPorKm
import app.corridacerta.dados.ItemManutencao
import app.corridacerta.dados.Posse
import app.corridacerta.dados.Sugestoes
import app.corridacerta.dados.TipoVeiculo
import app.corridacerta.dados.Valor
import app.corridacerta.dados.Veiculo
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
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.dados.alternarEnergia
import app.corridacerta.dados.combustiveis
import app.corridacerta.dados.energiaPorKm
import app.corridacerta.dados.soEletrico
import app.corridacerta.dados.tornarPrincipal
import app.corridacerta.util.reais
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ptBR = Locale.forLanguageTag("pt-BR")
/** "Gasolina + Elétrico": tudo que o veículo usa, a principal primeiro. */
private fun nomesEnergias(v: Veiculo) = v.combustiveis.joinToString(" + ") { app.corridacerta.dados.Energias.de(it).curto }

/** Cada etapa é uma pergunta só, como na ficha de avaliação do posto. */
enum class Etapa(val nome: String, val pergunta: String, val explica: String) {
    Veiculo("Veículo", "Qual é o seu veículo", "Tipo, o que ele usa (combustível ou energia) e se ele é seu, financiado ou alugado."),
    Consumo("Consumo", "Quanto ele gasta", "O consumo e o preço do combustível ou da energia são a maior parte do custo."),
    Manutencao("Manutenção", "Quanto custa manter", "Cada troca vira centavos por km; troque os valores comuns pelos seus."),
    Fixos("Custos do mês", "O que você paga todo mês", "Seguro, IPVA e parcela pesam mesmo parado; deixe vazio o que não tiver."),
    Uso("Uso", "Quanto você roda", "Os km do mês dividem os custos fixos; o hodômetro liga os lembretes."),
    Plataformas("Plataformas e regra", "Onde e como você roda", "As plataformas aparecem no registro; a regra dá o sinal de cada corrida no extrato."),
}

/** Guarda a etapa aberta ao girar o celular ou trocar de aba ("Resumo", "Abastecer", "Etapas:Consumo:1"). */
private val SalvarModo = androidx.compose.runtime.saveable.Saver<Modo, String>(
    save = { m -> when (m) { Modo.Resumo -> "Resumo"; Modo.Abastecer -> "Abastecer"; Modo.Pronta -> "Pronta"; is Modo.Etapas -> "Etapas:${m.atual.name}:${if (m.umaSo) 1 else 0}" } },
    restore = { t ->
        val p = t.split(':')
        when (p[0]) {
            "Abastecer" -> Modo.Abastecer
            "Pronta" -> Modo.Pronta
            "Etapas" -> Etapa.entries.firstOrNull { it.name == p.getOrNull(1) }?.let { Modo.Etapas(it, p.getOrNull(2) == "1") } ?: Modo.Resumo
            else -> Modo.Resumo
        }
    },
)

private sealed interface Modo {
    data object Resumo : Modo
    /** `umaSo`: veio do "Corrigir" do resumo; salva e volta. */
    data class Etapas(val atual: Etapa, val umaSo: Boolean) : Modo
    data object Abastecer : Modo
    data object Pronta : Modo
}

val INFO_CORRIDAS = listOf(
    TopicoInfo("O número grande", "É o custo por km rodando: combustível mais manutenção. É o que cada km tira do seu bolso e o que decide se uma corrida ou um desvio compensa."),
    TopicoInfo("Com os custos do mês", "Seguro, IPVA, parcela, aluguel, celular e depreciação, divididos pelos km que você roda no mês. Soma no custo total, que mostra o lucro de verdade."),
    TopicoInfo("De onde vêm os valores", "Consumo: o que você informa, ou o calculado pelos abastecimentos com tanque cheio. Preço: o que você informa, o do último abastecimento ou a média dos postos perto de você."),
    TopicoInfo("Lembretes", "Com o hodômetro e os km por mês, o app estima a quilometragem e avisa quando chegar a hora do óleo, dos pneus e da revisão."),
    TopicoInfo("Privacidade", "Os dados do veículo ficam guardados na sua conta, para voltar se você trocar de celular. Ninguém mais vê."),
)

/**
 * Custo do veículo (aba Corridas). Primeira vez: 5 etapas curtas, uma pergunta
 * por tela. Depois: o resumo (prontuário) com o custo por km no título, a conta
 * e cada parte aberta para corrigir no lugar.
 */
@Composable
fun TelaVeiculo(
    dep: Dependencias,
    /** Logo depois de criar a conta: etapas, depois "pronto". */
    primeiraVez: Boolean = false,
    /** Abre só esta etapa (Perfil › Configuração) e volta ao salvar. */
    abrirEtapa: Etapa? = null,
    aoSair: (() -> Unit)? = null,
    aoConcluir: (() -> Unit)? = null,
) {
    var v by remember { mutableStateOf(dep.veiculos.ler() ?: Veiculo()) }
    fun mudar(novo: Veiculo) { v = novo; dep.veiculos.salvar(novo) }
    var modo by rememberSaveable(stateSaver = SalvarModo) {
        mutableStateOf<Modo>(
            when {
                primeiraVez -> Modo.Etapas(Etapa.Veiculo, false)
                abrirEtapa != null -> Modo.Etapas(abrirEtapa, true)
                else -> Modo.Resumo
            },
        )
    }
    val sairDasEtapas: () -> Unit = { if (primeiraVez || abrirEtapa != null) aoSair?.invoke() else modo = Modo.Resumo }
    BackHandler(enabled = modo != Modo.Resumo || aoSair != null) {
        when (modo) {
            Modo.Resumo -> aoSair?.invoke()
            is Modo.Etapas -> sairDasEtapas()
            else -> modo = Modo.Resumo
        }
    }

    var mediaPostos by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(v.combustivel) {
        mediaPostos = runCatching {
            val onde = dep.localizacao.atual() ?: return@runCatching null
            Custo.mediana(dep.api.perto(onde.lat, onde.lng, RAIO_BUSCA_M, v.combustivel, "price").mapNotNull { it.prices[v.combustivel]?.price })
        }.getOrNull()
    }
    val custo = Custo.calcular(v, mediaPostos)

    // lembretes por notificação: pede a permissão quando há o que lembrar
    val contexto = LocalContext.current
    val pedirNotificacao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) app.corridacerta.lembretes.verificarLembretesAgora(contexto)
    }
    fun talvezPedirNotificacao(novo: Veiculo) {
        val temLembrete = listOf(novo.oleo, novo.pneus, novo.revisao).any { it.ultimoKm != null && it.intervaloKm != null }
        if (temLembrete) app.corridacerta.lembretes.verificarLembretesAgora(contexto)
        if (temLembrete && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val rolagem = rememberScrollState()
    LaunchedEffect(modo) { rolagem.scrollTo(0) }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rolagem)
            .padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        when (val m = modo) {
            is Modo.Etapas -> key(m.atual) {
                TelaEtapa(m.atual, m.umaSo, v, custo, ::mudar,
                    aoSair = sairDasEtapas,
                    aoIr = { e -> modo = Modo.Etapas(e, false) },
                    aoConcluir = {
                        val final = if (v.cadastrado) v else v.copy(cadastrado = true)
                        mudar(final)
                        talvezPedirNotificacao(final)
                        when {
                            primeiraVez -> modo = Modo.Pronta
                            abrirEtapa != null -> aoSair?.invoke()
                            else -> modo = Modo.Resumo
                        }
                    },
                )
            }
            Modo.Abastecer -> TelaAbastecer(v, custo, aoSair = { modo = Modo.Resumo }) { novo ->
                val final = v.copy(abastecimentos = (v.abastecimentos + novo).sortedBy { it.em }.takeLast(60))
                mudar(final)
                talvezPedirNotificacao(final)
                modo = Modo.Resumo
            }
            Modo.Pronta -> TelaPronta(v, custo) { aoConcluir?.invoke() }
            Modo.Resumo -> {
                aoSair?.let { BotaoIcone(Icones.voltar, "Voltar ao perfil", it) }
                if (!v.cadastrado) {
                    Comecar { modo = Modo.Etapas(Etapa.Veiculo, false) }
                } else {
                    Resumo(v, custo, aoCorrigir = { modo = Modo.Etapas(it, true) }, aoAbastecer = { modo = Modo.Abastecer })
                }
            }
        }
    }
}

@Composable
private fun Comecar(aoComecar: () -> Unit) {
    Moldura("Perfil · seu veículo", "Seu custo por km", "Quanto cada km rodado tira do seu bolso") {
        BotaoInfo("Custo do veículo", INFO_CORRIDAS)
    }
    EstadoVazio(
        Icones.carro,
        "6 perguntas curtas",
        "Veículo, consumo, manutenção, custos do mês, quanto você roda e em quais plataformas. Já deixamos valores comuns para você só conferir.",
    ) { BotaoAcao("Começar", aoComecar) }
    BasicText(
        "Fica guardado na sua conta. O extrato de corridas usa este custo.",
        style = Tipos.corpo.copy(color = Corrida.cores.tinta2, textAlign = TextAlign.Center),
        modifier = Modifier.fillMaxWidth(),
    )
}

/* ---------------- etapas ---------------- */

@Composable
private fun TelaEtapa(
    etapa: Etapa,
    umaSo: Boolean,
    v: Veiculo,
    custo: CustoPorKm,
    mudar: (Veiculo) -> Unit,
    aoSair: () -> Unit,
    aoIr: (Etapa) -> Unit,
    aoConcluir: () -> Unit,
) {
    val c = Corrida.cores
    val i = etapa.ordinal
    val total = Etapa.entries.size
    val comb = app.corridacerta.dados.Energias.de(v.combustivel)

    BotaoIcone(if (umaSo || i == 0) Icones.fechar else Icones.voltar, if (umaSo || i == 0) "Fechar" else "Etapa anterior", {
        if (umaSo || i == 0) aoSair() else aoIr(Etapa.entries[i - 1])
    })
    Moldura(
        if (umaSo) "Corrigir · ${etapa.nome}" else "Configuração · etapa ${i + 1} de $total",
        etapa.pergunta,
        etapa.explica,
        fim = "?",
    )
    if (!umaSo) Progresso(i + 1, total)

    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
        when (etapa) {
            Etapa.Veiculo -> {
                Grupo("Tipo") { Pilulas(TipoVeiculo.entries, v.tipo, { it.rotulo }) { mudar(v.copy(tipo = it)) } }
                Grupo("O que ele usa (marque todos)") {
                    val nomes = app.corridacerta.dados.Energias.TODAS.map { it.curto }
                    val marcadas = v.combustiveis.map { app.corridacerta.dados.Energias.de(it).curto }
                    PilulasMultiplas(nomes, marcadas) { nome ->
                        val e = app.corridacerta.dados.Energias.TODAS.first { it.curto == nome }
                        mudar(Sugestoes.aplicar(v.alternarEnergia(e.codigo)))
                    }
                }
                BasicText(
                    when {
                        v.soEletrico -> "Carro elétrico: o consumo vai em km por kWh e o preço em R$ por kWh."
                        app.corridacerta.dados.ELETRICO in v.combustiveis -> "Híbrido: cada energia tem o seu consumo; a primeira marcada entra no custo por km."
                        v.combustiveis.size > 1 -> "Flex ou GNV: cada um tem o seu consumo; a primeira marcada entra no custo por km."
                        else -> "Marque mais de um se for flex, tiver GNV ou for híbrido."
                    },
                    style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.rotulo),
                )
                Grupo("Ele é") { Pilulas(Posse.entries, v.posse, { it.rotulo }) { mudar(v.copy(posse = it)) } }
            }
            Etapa.Consumo -> {
              androidx.compose.runtime.key(v.combustiveis) {
                if (v.combustiveis.size > 1) {
                    BasicText("${comb.curto} · entra no custo por km".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
                }
                CampoNumero("Consumo", v.consumoKmL, comb.consumoUn, 1,
                    if (custo.consumo?.origem == app.corridacerta.dados.Origem.Abastecimentos) "Seus registros já calculam o real: ${numero(custo.consumo.valor, 1)} ${comb.consumoUn}"
                    else if (comb.eletrico) "Com duas recargas completas registradas, o app calcula o real" else "Com dois abastecimentos de tanque cheio, o app calcula o real") { mudar(v.copy(consumoKmL = it)) }
                CampoNumero("Preço ${comb.deArtigo} ${comb.porUnidade}", v.precoCombustivel, "R$", if (comb.eletrico) 2 else 3,
                    custo.preco?.takeIf { v.precoCombustivel == null }?.let { "Vazio: usa ${if (comb.eletrico) reais(it.valor) else reais3(it.valor)} (${origem(it)})" + if (comb.eletrico) ". Em casa, use a tarifa da conta de luz; em eletroposto, o preço do kWh." else "" }
                        ?: "Vazio: usa o último abastecimento ou a média dos postos perto") { mudar(v.copy(precoCombustivel = it)) }
                if (comb.temPosto) {
                    CampoNumero("Quanto costuma abastecer", v.litrosPorAbastecimento ?: v.tipo.litrosPadrao, comb.quantidadeUn, 0,
                        "Usado no \"compensa desviar?\" dos postos") { mudar(v.copy(litrosPorAbastecimento = it)) }
                }
                v.outrosCombustiveis.forEach { cod ->
                    val e = app.corridacerta.dados.Energias.de(cod)
                    Column(
                        Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linha, Raio.card).padding(Espaco.e2),
                        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
                    ) {
                        BasicText(e.curto.uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
                        CampoNumero("Consumo", v.consumosExtra[cod], e.consumoUn, 1) { n -> mudar(v.copy(consumosExtra = if (n == null) v.consumosExtra - cod else v.consumosExtra + (cod to n))) }
                        CampoNumero("Preço ${e.deArtigo} ${e.porUnidade}", v.precosExtra[cod], "R$", if (e.eletrico) 2 else 3,
                            if (e.eletrico) "Vazio: tarifa média de ${reais(app.corridacerta.dados.Energias.TARIFA_KWH_PADRAO)}" else null) { n -> mudar(v.copy(precosExtra = if (n == null) v.precosExtra - cod else v.precosExtra + (cod to n))) }
                        BasicText(
                            Custo.energiaPorKm(v, cod)?.let { "Rodar com ${e.curto.lowercase()}: ${reaisKm(it)}" } ?: "Preencha consumo e preço para ver o custo por km",
                            style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo),
                        )
                        Box(Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button) { mudar(v.tornarPrincipal(cod)) }, contentAlignment = Alignment.CenterStart) {
                            BasicText("Usar ${e.curto.lowercase()} no custo por km", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
              }
            }
            Etapa.Manutencao -> {
                if (!v.soEletrico) ItemEditavel("Troca de óleo", v.oleo) { mudar(v.copy(oleo = it)) }
                ItemEditavel("Pneus", v.pneus) { mudar(v.copy(pneus = it)) }
                ItemEditavel("Revisão", v.revisao) { mudar(v.copy(revisao = it)) }
            }
            Etapa.Fixos -> {
                if (v.posse != Posse.Proprio) {
                    CampoNumero(if (v.posse == Posse.Alugado) "Aluguel por mês" else "Parcela por mês", v.aluguelOuParcelaMes, "R$", 2) { mudar(v.copy(aluguelOuParcelaMes = it)) }
                }
                CampoNumero("Seguro por ano", v.seguroAno, "R$", 2) { mudar(v.copy(seguroAno = it)) }
                CampoNumero("IPVA e licenciamento por ano", v.ipvaLicenciamentoAno, "R$", 2) { mudar(v.copy(ipvaLicenciamentoAno = it)) }
                CampoNumero("Plano de celular por mês", v.celularMes, "R$", 2) { mudar(v.copy(celularMes = it)) }
                if (v.posse != Posse.Alugado) {
                    CampoNumero("Quanto o veículo vale hoje", v.valorVeiculo, "R$", 0, "Para a depreciação: o valor que ele perde rodando") { mudar(v.copy(valorVeiculo = it)) }
                    CampoNumero("Perde de valor por ano", v.depreciacaoAnoPct, "%", 0) { mudar(v.copy(depreciacaoAnoPct = it ?: 0.0)) }
                }
            }
            Etapa.Plataformas -> {
                Grupo("Plataformas (marque todas)") {
                    PilulasMultiplas(app.corridacerta.dados.PLATAFORMAS, v.plataformas) { p ->
                        mudar(v.copy(plataformas = if (p in v.plataformas) v.plataformas - p else v.plataformas + p))
                    }
                }
                CampoNumero("Corrida boa paga pelo menos", v.minimoPorKm, "R$", 2,
                    "por km rodado (com o embarque). Cada corrida do extrato ganha o sinal Compensou, Ficou perto ou Não compensou.") { mudar(v.copy(minimoPorKm = it ?: 2.0)) }
            }
            Etapa.Uso -> {
                CampoNumero("Km rodados por mês", v.kmPorMes?.toDouble(), "km", 0, "Vazio: estimado pelos abastecimentos") { mudar(v.copy(kmPorMes = it?.toInt())) }
                CampoNumero("Hodômetro agora", v.hodometroKm?.toDouble(), "km", 0,
                    Custo.hodometroAtual(v)?.takeIf { v.hodometroKm == null }?.let { "Último registro: ${milharKm(it)}. Liga os lembretes de manutenção" } ?: "Liga os lembretes de óleo, pneus e revisão") {
                    mudar(v.copy(hodometroKm = it?.toInt(), hodometroEm = Instant.now().toString()))
                }
            }
        }
    }

    // o número aparece enquanto a pessoa preenche
    Previa(custo)

    val ultima = i == total - 1
    BotaoAcao(
        when {
            umaSo -> "Salvar"
            ultima -> "Ver meu custo por km"
            else -> "Continuar"
        },
        {
            when {
                umaSo || ultima -> aoConcluir()
                etapa == Etapa.Veiculo && !v.cadastrado -> { mudar(Sugestoes.aplicar(v)); aoIr(Etapa.Consumo) }
                else -> aoIr(Etapa.entries[i + 1])
            }
        },
    )
    if (!umaSo && !ultima && etapa != Etapa.Veiculo) {
        Box(Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).clickable(role = Role.Button) { aoIr(Etapa.entries[i + 1]) }, contentAlignment = Alignment.Center) {
            BasicText("Pular esta etapa", style = Tipos.corpo.copy(color = c.tinta2))
        }
    }
}

@Composable
private fun Progresso(feitos: Int, total: Int) {
    val c = Corrida.cores
    Row(Modifier.fillMaxWidth().semantics { contentDescription = "Etapa $feitos de $total" }, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        repeat(total) { i ->
            val cheio = i < feitos
            Box(
                Modifier.weight(1f).height(8.dp)
                    .background(if (cheio) c.tinta else c.rebaixo, Raio.pilula)
                    .border(1.dp, if (cheio) c.tinta else c.linhaForte, Raio.pilula),
            )
        }
    }
}

@Composable
private fun Previa(custo: CustoPorKm) {
    val c = Corrida.cores
    val v = custo.variavel ?: return
    Row(
        Modifier.fillMaxWidth().background(c.rebaixo, Raio.controle).padding(Espaco.e2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText("Até aqui", style = Tipos.corpo.copy(color = c.tinta2))
            custo.total?.takeIf { custo.fixosMes.isNotEmpty() }?.let { BasicText("com os custos do mês: ${reaisKm(it)}", style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.rotulo, lineHeight = Escala.t1)) }
        }
        BasicText("${reaisKm(v)} por km", style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t2))
    }
}

@Composable
private fun Grupo(rotulo: String, conteudo: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        BasicText(rotulo, style = Tipos.corpo.copy(color = Corrida.cores.tinta2))
        conteudo()
    }
}

/* ---------------- resumo (prontuário) ---------------- */

@Composable
private fun Resumo(v: Veiculo, custo: CustoPorKm, aoCorrigir: (Etapa) -> Unit, aoAbastecer: () -> Unit) {
    val c = Corrida.cores
    val comb = app.corridacerta.dados.Energias.de(v.combustivel)
    Moldura(
        "Perfil · seu veículo",
        custo.variavel?.let { "${reaisKm(it)} por km" } ?: "Seu custo por km",
        when {
            custo.variavel == null -> "Falta ${custo.faltando.joinToString(" e ")}"
            custo.total != null && custo.fixosMes.isNotEmpty() -> "Com os custos do mês: ${reaisKm(custo.total)} por km"
            else -> "Só o que gasta rodando: combustível e manutenção"
        },
    ) { BotaoInfo("Custo do veículo", INFO_CORRIDAS) }

    Custo.lembretes(v, Custo.hodometroProjetado(v, Instant.now())).filter { it.faltamKm <= 500 }.forEach { l ->
        Aviso(
            if (l.faltamKm < 0) "${l.nome}: passou cerca de ${milharKm(-l.faltamKm)} do prazo."
            else "${l.nome} em cerca de ${milharKm(l.faltamKm)}.",
            cor = if (l.faltamKm < 0) c.erro else c.alerta,
        )
    }

    AConta(custo)

    Column {
        Sobrelinha("Seu veículo")
        Spacer(Modifier.height(Espaco.e1))
        val itensManut = if (v.soEletrico) listOf(v.pneus, v.revisao) else listOf(v.oleo, v.pneus, v.revisao)
        val m = itensManut.count { it.custo != null && it.intervaloKm != null }
        LinhaResumo(Etapa.Veiculo, "${v.tipo.rotulo} · ${nomesEnergias(v)} · ${v.posse.rotulo}", aoCorrigir)
        LinhaResumo(Etapa.Consumo, listOfNotNull(custo.consumo?.let { "${numero(it.valor, 1)} ${comb.consumoUn}" }, custo.preco?.let { if (comb.eletrico) reais(it.valor) + "/kWh" else reais3(it.valor) }).joinToString(" · ").ifEmpty { "falta preencher" }, aoCorrigir)
        LinhaResumo(Etapa.Manutencao, if (m == 0) "nada ainda" else "$m de ${itensManut.size} itens", aoCorrigir)
        LinhaResumo(Etapa.Fixos, if (custo.fixosMes.isEmpty()) "nenhum" else "${reais(custo.fixosMesTotal)} por mês", aoCorrigir)
        LinhaResumo(Etapa.Plataformas, (v.plataformas.joinToString(", ").ifEmpty { "nenhuma marcada" }) + " · corrida boa: ${reais(v.minimoPorKm)}/km", aoCorrigir)
        LinhaResumo(Etapa.Uso, listOfNotNull(custo.kmMes?.let { "${milharKm(it.valor.toInt())} por mês" }, Custo.hodometroAtual(v)?.let { "hodômetro ${milharKm(it)}" }).joinToString(" · ").ifEmpty { "falta preencher" }, aoCorrigir)
    }

    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        Sobrelinha(if (comb.eletrico) "Recargas" else "Abastecimentos")
        val data = DateTimeFormatter.ofPattern("dd/MM", ptBR).withZone(ZoneId.systemDefault())
        if (v.abastecimentos.isEmpty()) {
            BasicText(if (comb.eletrico) "Registre duas recargas completas e o consumo sai do seu próprio carro." else "Registre com tanque cheio duas vezes e o consumo sai da sua própria bomba.", style = Tipos.corpo.copy(color = c.tinta2))
        }
        v.abastecimentos.sortedByDescending { it.em }.take(5).forEach { a ->
            val ea = app.corridacerta.dados.Energias.de(a.energia ?: v.combustivel)
            Linha(
                "${runCatching { data.format(Instant.parse(a.em)) }.getOrDefault("")} · ${milharKm(a.hodometroKm)}",
                reais(a.litros * a.precoLitro),
                "${numero(a.litros, 1)} ${ea.quantidadeUn} ${if (v.combustiveis.size > 1) ea.curto.lowercase() + " " else ""}a ${if (ea.eletrico) reais(a.precoLitro) else reais3(a.precoLitro)}${if (a.tanqueCheio) (if (ea.eletrico) " · carga completa" else " · tanque cheio") else ""}",
            )
        }
        BotaoLinha(if (comb.eletrico) "Registrar recarga" else "Registrar abastecimento", aoAbastecer, Modifier.fillMaxWidth())
    }
}

@Composable
private fun LinhaResumo(etapa: Etapa, resumo: String, aoCorrigir: (Etapa) -> Unit) {
    val c = Corrida.cores
    Row(
        Modifier.fillMaxWidth().heightIn(min = Espaco.alvo)
            .drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .clickable(role = Role.Button, onClickLabel = "Corrigir ${etapa.nome}") { aoCorrigir(etapa) }
            .padding(vertical = Espaco.e1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(etapa.nome, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
            BasicText(resumo, style = Tipos.corpo.copy(color = c.tinta2))
        }
        BasicText("Corrigir", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
    }
}

/** A conta inteira, linha por linha: o número tem que ser conferível (ESCOPO M-B). */
@Composable
private fun AConta(custo: CustoPorKm) {
    val c = Corrida.cores
    Column(Modifier.fillMaxWidth().border(1.dp, c.linhaForte, Raio.card).background(c.superficie, Raio.card).padding(Espaco.e2), verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        BasicText("A conta".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3), modifier = Modifier.semantics { heading() })
        if (custo.variaveis.isEmpty()) {
            BasicText("Falta ${custo.faltando.joinToString(" e ")}. Toque em \"Consumo\" abaixo.", style = Tipos.corpo.copy(color = c.tinta2))
            return@Column
        }
        custo.variaveis.forEach { Linha(it.nome, "${reaisKm(it.porKm)}/km", it.conta) }
        custo.variavel?.let { Linha("Rodando", "${reaisKm(it)}/km", null, forte = true) }
        if (custo.fixosMes.isNotEmpty()) {
            val km = custo.kmMes
            custo.fixosMes.forEach { Linha(it.nome, "${reais(it.porKm)}/mês", it.conta.takeIf { t -> t != "por mês" }) }
            Linha(
                "Fixos por km",
                if (km != null) "${reaisKm(custo.fixosMesTotal / km.valor)}/km" else "—",
                if (km != null) "${reais(custo.fixosMesTotal)} ÷ ${milharKm(km.valor.toInt())} no mês" else "falta km rodados por mês",
            )
            custo.total?.let { Linha("Total", "${reaisKm(it)}/km", "o lucro de verdade sai daqui", forte = true) }
        }
    }
}

@Composable
private fun Linha(rotulo: String, valor: String, detalhe: String?, forte: Boolean = false) {
    val c = Corrida.cores
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
        Column(Modifier.weight(1f)) {
            BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = if (forte) FontWeight.Bold else FontWeight.Normal))
            detalhe?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo, lineHeight = Escala.t1)) }
        }
        BasicText(valor, style = Tipos.numero.copy(color = c.tinta, fontSize = if (forte) Escala.t2 else Escala.t1))
    }
}

/* ---------------- abastecer ---------------- */

@Composable
private fun TelaAbastecer(v: Veiculo, custo: CustoPorKm, aoSair: () -> Unit, aoSalvar: (Abastecimento) -> Unit) {
    val c = Corrida.cores
    var hodometro by rememberSaveable { mutableStateOf<Double?>(Custo.hodometroAtual(v)?.toDouble()) }
    var litros by rememberSaveable { mutableStateOf<Double?>(null) }
    var preco by rememberSaveable { mutableStateOf(custo.preco?.valor) }
    var cheio by rememberSaveable { mutableStateOf(true) }
    // qual energia foi posta (híbrido/flex): começa na principal
    var energia by rememberSaveable { mutableStateOf(v.combustivel) }
    val en = app.corridacerta.dados.Energias.de(energia)
    val ultimo = v.abastecimentos.maxOfOrNull { it.hodometroKm }
    val erro = if (ultimo != null && hodometro != null && hodometro!!.toInt() <= ultimo) {
        "O hodômetro precisa passar do último abastecimento (${milharKm(ultimo)})."
    } else null

    BotaoIcone(Icones.fechar, "Fechar sem salvar", aoSair)
    Moldura(if (en.eletrico) "Seu veículo · recarga" else "Seu veículo · abastecimento", if (en.eletrico) "Quanto você carregou" else "Quanto você abasteceu",
        if (en.eletrico) "Com duas recargas completas, o consumo sai do seu carro." else "Com tanque cheio duas vezes, o consumo sai da sua bomba.", fim = "?")
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
        if (v.combustiveis.size > 1) {
            Grupo("O que você pôs") { Pilulas(v.combustiveis, energia, { app.corridacerta.dados.Energias.de(it).curto }) { energia = it; preco = null } }
        }
        CampoNumero("Hodômetro", hodometro, "km", 0) { hodometro = it }
        CampoNumero(if (en.eletrico) "kWh carregados" else if (en.unidade == "m³") "Metros cúbicos" else "Litros", litros, en.quantidadeUn, 2) { litros = it }
        // trocou a energia, o preço zera: o campo nasce de novo para não mostrar o valor velho
        key(energia) { CampoNumero("Preço ${en.porUnidade}", preco, "R$", if (en.eletrico) 2 else 3) { preco = it } }
        Grupo(if (en.eletrico) "Carregou até o fim?" else "Encheu o tanque?") {
            Pilulas(listOf(true, false), cheio, { if (it) (if (en.eletrico) "Carga completa" else "Tanque cheio") else "Não completei" }) { cheio = it }
        }
    }
    erro?.let { Aviso(it, cor = c.erro) }
    val pronto = hodometro != null && (litros ?: 0.0) > 0 && (preco ?: 0.0) > 0 && erro == null
    if (pronto) {
        BotaoAcao(if (en.eletrico) "Salvar recarga" else "Salvar abastecimento", { aoSalvar(Abastecimento(Instant.now().toString(), hodometro!!.toInt(), litros!!, preco!!, cheio, energia)) })
    } else {
        BotaoLinha("Preencha hodômetro, ${if (en.eletrico) "kWh" else if (en.unidade == "m³") "m³" else "litros"} e preço", {}, Modifier.fillMaxWidth(), enabled = false)
    }
}

/* ---------------- pronto ---------------- */

@Composable
private fun TelaPronta(v: Veiculo, custo: CustoPorKm, aoIr: () -> Unit) {
    val c = Corrida.cores
    val comb = app.corridacerta.dados.Energias.de(v.combustivel)
    val valorKm = custo.total ?: custo.variavel
    // subtítulo numa linha só (DESIGN 6.6); o porquê vai no texto abaixo
    Moldura("Configuração · pronta", valorKm?.let { reaisKm(it) } ?: "Quase lá",
        when {
            valorKm == null -> "Falta ${custo.faltando.joinToString(" e ")}"
            custo.total != null && custo.fixosMes.isNotEmpty() -> "Por km: ${reaisKm(custo.variavel!!)} rodando + os custos do mês"
            else -> "Quanto cada km rodado custa"
        })
    if (valorKm != null) BasicText("É o que separa o que você recebe do que sobra.", style = Tipos.corpo.copy(color = c.tinta2))
    Column {
        listOf(
            "Veículo" to "${v.tipo.rotulo} · ${nomesEnergias(v)} · ${v.posse.rotulo}",
            "Consumo" to (custo.consumo?.let { "${numero(it.valor, 1)} ${comb.consumoUn}" } ?: "—"),
            "Plataformas" to v.plataformas.joinToString(", ").ifEmpty { "nenhuma" },
            "Corrida boa" to "${reais(v.minimoPorKm)}/km ou mais",
        ).forEach { (r, valor) ->
            Row(Modifier.fillMaxWidth().drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(vertical = Espaco.e1), horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                BasicText(r, Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta2))
                BasicText(valor, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
            }
        }
    }
    BasicText("Dá para mudar tudo depois em Perfil › Configuração.", style = Tipos.corpo.copy(color = c.tinta2))
    BotaoAcao("Ir para minhas corridas", aoIr)
}

/* ---------------- peças ---------------- */

@Composable
private fun PilulasMultiplas(opcoes: List<String>, marcadas: List<String>, aoAlternar: (String) -> Unit) {
    val c = Corrida.cores
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e1), verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        for (op in opcoes) {
            val on = op in marcadas
            Box(
                Modifier.heightIn(min = Espaco.alvo)
                    .background(if (on) c.tinta else c.superficie, Raio.pilula)
                    .border(1.dp, if (on) c.tinta else c.linhaForte, Raio.pilula)
                    .toggleable(on, role = Role.Checkbox) { aoAlternar(op) }
                    .padding(horizontal = Espaco.e2),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(op, style = Tipos.corpo.copy(color = if (on) c.fundo else c.tinta2, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium))
            }
        }
    }
}

@Composable
private fun <T> Pilulas(opcoes: List<T>, atual: T, rotulo: (T) -> String, aoEscolher: (T) -> Unit) {
    val c = Corrida.cores
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        for (op in opcoes) {
            val ativo = op == atual
            Box(
                Modifier.heightIn(min = Espaco.alvo)
                    .background(if (ativo) c.tinta else c.superficie, Raio.pilula)
                    .border(1.dp, if (ativo) c.tinta else c.linhaForte, Raio.pilula)
                    .selectable(selected = ativo, role = Role.RadioButton) { aoEscolher(op) }
                    .padding(horizontal = Espaco.e2),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(rotulo(op), style = Tipos.corpo.copy(color = if (ativo) c.fundo else c.tinta2, fontWeight = if (ativo) FontWeight.SemiBold else FontWeight.Medium))
            }
        }
    }
}

@Composable
private fun ItemEditavel(nome: String, item: ItemManutencao, aoMudar: (ItemManutencao) -> Unit) {
    val c = Corrida.cores
    Column(
        Modifier.fillMaxWidth().border(1.dp, c.linha, Raio.card).padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e1),
    ) {
        BasicText(nome, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
        Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            Box(Modifier.weight(1f)) { CampoNumero("Custo", item.custo, "R$", 0) { aoMudar(item.copy(custo = it)) } }
            Box(Modifier.weight(1f)) { CampoNumero("A cada", item.intervaloKm?.toDouble(), "km", 0) { aoMudar(item.copy(intervaloKm = it?.toInt())) } }
        }
        CampoNumero("Última vez no hodômetro (opcional)", item.ultimoKm?.toDouble(), "km", 0) { aoMudar(item.copy(ultimoKm = it?.toInt())) }
    }
}

/**
 * Campo de número com vírgula. Guarda o texto digitado (para "6," não virar "6")
 * e avisa o valor lido a cada tecla; vazio = null.
 */
@Composable
private fun CampoNumero(rotulo: String, valor: Double?, sufixo: String, casas: Int, ajuda: String? = null, aoMudar: (Double?) -> Unit) {
    val c = Corrida.cores
    if (sufixo == "R$" && casas > 0) { CampoDinheiro(rotulo, valor, casas, ajuda, aoMudar); return }
    var texto by remember { mutableStateOf(valor?.let { if (sufixo == "R$" && casas == 2) DecimalFormat("0.00", DecimalFormatSymbols(ptBR)).format(it) else formatarCampo(it, casas) } ?: "") }
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta2))
        Row(
            Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(horizontal = Espaco.e2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espaco.e1),
        ) {
            if (sufixo == "R$") BasicText("R$", style = Tipos.corpo.copy(color = c.tinta3))
            BasicTextField(
                value = texto,
                onValueChange = { novo ->
                    val limpo = novo.filter { it.isDigit() || it == ',' || it == '.' }.replace('.', ',').take(12)
                    if (casas == 0 && limpo.contains(',')) return@BasicTextField
                    if (limpo.count { it == ',' } > 1) return@BasicTextField
                    texto = limpo
                    aoMudar(lerNumero(limpo))
                },
                singleLine = true,
                textStyle = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1),
                cursorBrush = SolidColor(c.tinta),
                keyboardOptions = KeyboardOptions(keyboardType = if (casas == 0) KeyboardType.Number else KeyboardType.Decimal),
                modifier = Modifier.weight(1f).semantics { contentDescription = rotulo },
            )
            if (sufixo != "R$") BasicText(sufixo, style = Tipos.corpo.copy(color = c.tinta3))
        }
        ajuda?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.rotulo, lineHeight = Escala.t1)) }
    }
}

private fun origem(v: Valor) = v.origem.rotulo

/** "6,5" ou "6.5" → 6.5; vazio ou só vírgula → null. */
/** Dinheiro como na maquininha: a vírgula fica parada e os dígitos entram pela direita. */
@Composable
private fun CampoDinheiro(rotulo: String, valor: Double?, casas: Int, ajuda: String?, aoMudar: (Double?) -> Unit) {
    val c = Corrida.cores
    var digitos by remember { mutableStateOf(app.corridacerta.util.Maquininha.digitosDe(valor, casas)) }
    val mostrado = app.corridacerta.util.Maquininha.formatar(digitos, casas)
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta2))
        Row(
            Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(horizontal = Espaco.e2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espaco.e1),
        ) {
            BasicText("R$", style = Tipos.corpo.copy(color = c.tinta3))
            BasicTextField(
                value = androidx.compose.ui.text.input.TextFieldValue(mostrado, androidx.compose.ui.text.TextRange(mostrado.length)),
                onValueChange = { novo ->
                    digitos = app.corridacerta.util.Maquininha.mudar(digitos, mostrado, novo.text)
                    aoMudar(app.corridacerta.util.Maquininha.valor(digitos, casas))
                },
                singleLine = true,
                textStyle = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1),
                cursorBrush = SolidColor(c.tinta),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.weight(1f).semantics { contentDescription = rotulo },
                decorationBox = { campo ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (mostrado.isEmpty()) BasicText(if (casas == 3) "0,000" else "0,00", style = Tipos.numero.copy(color = c.tinta3, fontSize = Escala.t1))
                        campo()
                    }
                },
            )
        }
        ajuda?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.rotulo, lineHeight = Escala.t1)) }
    }
}

internal fun lerNumero(texto: String): Double? = texto.replace(',', '.').trimEnd('.').toDoubleOrNull()

internal fun formatarCampo(v: Double, casas: Int): String =
    if (casas == 0) v.toLong().toString() else DecimalFormat("0." + "#".repeat(casas), DecimalFormatSymbols(ptBR)).format(v)

private fun numero(v: Double, casas: Int) = DecimalFormat(if (casas == 0) "#,##0" else "#,##0." + "0".repeat(casas), DecimalFormatSymbols(ptBR)).format(v)
private fun milharKm(km: Int) = numero(km.toDouble(), 0) + " km"
private fun reais3(v: Double) = "R$ " + DecimalFormat("0.000", DecimalFormatSymbols(ptBR)).format(v)

/** Custo por km: abaixo de 10 centavos, 3 casas (R$ 0,043); acima, 2. */
internal fun reaisKm(v: Double): String =
    if (v < 0.10) "R$ " + DecimalFormat("0.000", DecimalFormatSymbols(ptBR)).format(v) else reais(v)
