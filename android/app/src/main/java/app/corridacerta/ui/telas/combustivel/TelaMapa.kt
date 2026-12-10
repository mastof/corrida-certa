package app.corridacerta.ui.telas.combustivel

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.draw.scale
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icone
import kotlinx.serialization.Serializable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.PendenteProxima
import app.corridacerta.dados.Ponto
import app.corridacerta.dados.Posto
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.EstadoVazio
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.mapa.MapaPostos
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.Combustivel
import app.corridacerta.util.distancia
import app.corridacerta.util.nomeDaBandeira
import app.corridacerta.util.nomeDoPosto
import app.corridacerta.util.plural
import app.corridacerta.util.precoBomba
import kotlin.math.roundToInt

/** Navegação interna da aba Combustível (vai como JSON para o estado salvo). */
@Serializable
sealed interface Rota {
    @Serializable data object Mapa : Rota
    @Serializable data class Posto(val id: Int) : Rota
    @Serializable data class Informar(val postoId: Int, val combustivel: Combustivel) : Rota
    @Serializable data class Confere(val pendente: Conferir) : Rota
    @Serializable data class Avaliar(val postoId: Int, val nome: String) : Rota
    @Serializable data class Comentarios(val postoId: Int, val nome: String) : Rota
}

/** O que a tela "Confere?" mostra. */
@Serializable
data class Conferir(
    val contribuicaoId: Int,
    val postoId: Int,
    val postoNome: String,
    val combustivel: String,
    val preco: Double,
    val criadoEm: String,
    val score: Double,
    val necessario: Double,
    val autor: app.corridacerta.dados.Autor? = null,
)

/** Página oficial do levantamento de preços da ANP (fonte dos preços de referência). */
private const val FONTE_ANP = "https://www.gov.br/anp/pt-br/assuntos/precos-e-defesa-da-concorrencia/precos/levantamento-de-precos-de-combustiveis-ultimas-semanas-pesquisadas"

private val COMBUSTIVEIS_MAPA = listOf(Combustivel.Gasolina, Combustivel.Etanol, Combustivel.Aditivada, Combustivel.DieselS10, Combustivel.Gnv)

private val SALVA_PILHA = Saver<List<Rota>, String>(save = { pilhaEmTexto(it) }, restore = { pilhaDoTexto(it) })

private val PERMISSOES = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/**
 * O que o mapa buscou. Fica na aba (não na tela do mapa): abrir um posto e
 * voltar não lê o GPS nem baixa os postos de novo.
 */
private class DadosMapa {
    var eu by mutableStateOf<Ponto?>(null)
    var postos by mutableStateOf<List<Posto>>(emptyList())
    var paraConferir by mutableStateOf<PendenteProxima?>(null)
    var erro by mutableStateOf<String?>(null)
    var carregando by mutableStateOf(true)
    /** Onde o mapa estava: ao voltar de um posto, ele reabre no mesmo lugar e zoom. */
    var camera: org.maplibre.android.camera.CameraPosition? = null
    private var busca = 0

    suspend fun carregar(dep: Dependencias, combustivel: Combustivel) {
        val minha = ++busca
        carregando = true
        erro = null
        try {
            val onde = dep.localizacao.atual() ?: eu
            if (onde == null) {
                erro = "Não deu para saber onde você está. Ligue a localização do celular e tente de novo."
            } else {
                eu = onde
                postos = dep.api.perto(onde.lat, onde.lng, RAIO_BUSCA_M, combustivel.codigo, "distance")
                paraConferir = runCatching {
                    dep.api.pendentesPerto(dep.conta.garantirToken(), onde, 300).firstOrNull { it.kind == "price" }
                }.getOrNull()
            }
        } catch (e: Exception) {
            erro = mensagemDeErro(e)
        } finally {
            // uma busca cancelada (trocou o combustível) não apaga o "procurando" da nova
            if (minha == busca) carregando = false
        }
    }
}

@Composable
fun TelaCombustivel(dep: Dependencias) {
    var pilha by rememberSaveable(stateSaver = SALVA_PILHA) { mutableStateOf(listOf<Rota>(Rota.Mapa)) }
    var combustivel by rememberSaveable { mutableStateOf(Combustivel.Gasolina) }
    // fica aqui (e não na tela do mapa) para não reabrir ao voltar de um posto
    var folhaAberta by rememberSaveable { mutableStateOf(true) }
    val dados = remember { DadosMapa() }
    var tentativa by remember { mutableIntStateOf(0) }
    var temPermissao by remember { mutableStateOf(dep.localizacao.temPermissao()) }

    // voltou das configurações do Android: confere a permissão de novo
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) temPermissao = dep.localizacao.temPermissao() }
        ciclo.addObserver(obs)
        onDispose { ciclo.removeObserver(obs) }
    }
    // busca só ao ganhar a permissão, trocar o combustível, atualizar ou tentar de novo
    LaunchedEffect(temPermissao, combustivel, tentativa) {
        if (temPermissao) dados.carregar(dep, combustivel)
    }

    fun ir(r: Rota) { pilha = pilha + r }
    fun voltar() { if (pilha.size > 1) pilha = pilha.dropLast(1) }
    // troca a tela do topo: do "Confere?" para o "Informar", o voltar não cai de novo no voto
    fun trocar(r: Rota) { pilha = pilha.dropLast(1) + r }
    BackHandler(enabled = pilha.size > 1) { voltar() }
    // o botão diz para onde o voltar leva
    val rotuloVoltar = if (pilha.getOrNull(pilha.lastIndex - 1) is Rota.Posto) "Voltar ao posto" else "Voltar ao mapa"

    when (val r = pilha.last()) {
        Rota.Mapa -> TelaMapa(
            dep, dados, temPermissao, { temPermissao = it }, combustivel, { combustivel = it },
            folhaAberta, { folhaAberta = it }, { tentativa++ }, ::ir,
        )
        is Rota.Posto -> TelaPosto(dep, r.id, combustivel, ::ir, ::voltar)
        is Rota.Informar -> TelaInformar(dep, r.postoId, r.combustivel, rotuloVoltar, ::voltar)
        is Rota.Confere -> TelaConfere(dep, r.pendente, rotuloVoltar, ::voltar) { trocar(Rota.Informar(r.pendente.postoId, it)) }
        is Rota.Avaliar -> TelaAvaliar(dep, r.postoId, r.nome, ::voltar)
        is Rota.Comentarios -> TelaComentarios(dep, r.postoId, r.nome, ::voltar)
    }
}

@Composable
private fun TelaMapa(
    dep: Dependencias,
    dados: DadosMapa,
    temPermissao: Boolean,
    aoMudarPermissao: (Boolean) -> Unit,
    combustivel: Combustivel,
    aoTrocarCombustivel: (Combustivel) -> Unit,
    folhaAberta: Boolean,
    aoMudarFolha: (Boolean) -> Unit,
    aoAtualizar: () -> Unit,
    ir: (Rota) -> Unit,
) {
    val c = Corrida.cores
    val contexto = LocalContext.current
    val eu = dados.eu
    val postos = dados.postos
    val paraConferir = dados.paraConferir
    val erro = dados.erro
    val carregando = dados.carregando
    var avisoNavegacao by remember { mutableStateOf(false) }
    var alturaFolha by remember { mutableIntStateOf(0) }
    // negada de vez: o Android nem mostra mais o pedido, só dá pelas configurações
    var negada by rememberSaveable { mutableStateOf(false) }

    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val ok = dep.localizacao.temPermissao()
        aoMudarPermissao(ok)
        negada = !ok && contexto.acharAtividade()?.let { a ->
            PERMISSOES.none { ActivityCompat.shouldShowRequestPermissionRationale(a, it) }
        } == true
    }

    if (!temPermissao) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Espaco.e2, vertical = Espaco.e3),
            verticalArrangement = Arrangement.spacedBy(Espaco.e3),
        ) {
            Moldura("Postos · raio de 3 km", "Combustível", "Preços de hoje perto de você")
            if (negada) {
                EstadoVazio(
                    Icones.mira,
                    "Localização bloqueada para o app",
                    "Sem ela não dá para achar postos perto. Libere em Configurações › Permissões › Localização e volte aqui.",
                ) {
                    BotaoAcao("Abrir configurações", { abrirConfiguracoesDoApp(contexto) })
                }
            } else {
                EstadoVazio(
                    Icones.mira,
                    "Veja os postos perto de você",
                    "A localização serve só para achar postos num raio de 3 km e para conferir que você está no posto quando informar um preço.",
                ) {
                    BotaoAcao("Usar minha localização", { pedirPermissao.launch(PERMISSOES) })
                }
            }
        }
        return
    }

    val comPreco = postos.filter { it.prices[combustivel.codigo] != null }.sortedBy { it.prices.getValue(combustivel.codigo).price }
    val maisBarato = comPreco.firstOrNull()

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e3, bottom = Espaco.e2), verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
            Moldura("Postos · raio de 3 km", "Combustível", subtituloMapa(postos.size, comPreco.size, carregando)) {
                app.corridacerta.ui.componentes.BotaoInfo("Combustível", listOf(
                    app.corridacerta.ui.componentes.TopicoInfo(
                        "De onde vêm os preços",
                        "Toda semana o app puxa os preços de referência do levantamento público de preços da ANP (Agência Nacional do Petróleo). Os motoristas atualizam no dia a dia. Cada preço mostra a fonte e a idade. O Corrida Certa não é um app do governo, não é ligado à ANP e não representa nenhum órgão público; os preços informados pelos motoristas não são oficiais.",
                        link = "Ver a fonte oficial na ANP (gov.br)" to FONTE_ANP,
                    ),
                    app.corridacerta.ui.componentes.TopicoInfo("Informar e conferir", "No posto (até 300 m), informe o preço da bomba. Ele vale para todos quando outros motoristas conferirem: 3 confirmações, ou 5 se o preço for muito diferente."),
                    app.corridacerta.ui.componentes.TopicoInfo("Pontos", "Preço confirmado dá 10 pontos; votar com a maioria, 2. Mais pontos, mais peso no seu voto. Ficar 30 dias sem participar tira pontos."),
                    app.corridacerta.ui.componentes.TopicoInfo("Compensa desviar?", "No detalhe do posto, o app compara com o posto com preço mais perto de você e desconta o custo do desvio, pelo custo por km do seu veículo (Perfil › Configuração › Seu veículo)."),
                ))
                BotaoIcone(Icones.mira, "Atualizar postos perto de mim", aoAtualizar)
            }
            SeletorCombustivel(COMBUSTIVEIS_MAPA, combustivel, aoTrocarCombustivel)
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val centro = eu
            if (centro != null) {
                MapaPostos(
                    centro = centro,
                    eu = eu,
                    postos = postos,
                    combustivel = combustivel.codigo,
                    maisBaratoId = maisBarato?.id,
                    aoTocarPosto = { ir(Rota.Posto(it)) },
                    modifier = Modifier.fillMaxSize(),
                    folgaInferiorPx = alturaFolha,
                    cameraSalva = dados.camera,
                    aoPararCamera = { dados.camera = it },
                )
            } else {
                Box(Modifier.fillMaxSize().background(c.rebaixo))
            }

            // erro sempre aparece: a folha abre sozinha
            val aberta = folhaAberta || erro != null
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { alturaFolha = it.height }
                    .shadow(16.dp, Raio.folha, clip = false)
                    .background(c.superficie, Raio.folha)
                    .border(1.dp, c.linhaForte, Raio.folha)
                    // arrastar para baixo recolhe, para cima abre; e o toque na folha não passa para o mapa
                    .pointerInput(Unit) {
                        var arrasto = 0f
                        detectVerticalDragGestures(
                            onDragStart = { arrasto = 0f },
                            onDragEnd = {
                                if (arrasto > LIMIAR_ARRASTO) aoMudarFolha(false)
                                else if (arrasto < -LIMIAR_ARRASTO) aoMudarFolha(true)
                            },
                        ) { mudanca, dy -> mudanca.consume(); arrasto += dy }
                    }
                    .pointerInput(Unit) { detectTapGestures { } }
                    .animateContentSize()
                    .padding(start = Espaco.e2, end = Espaco.e2, bottom = if (aberta) Espaco.e2 else Espaco.e1),
                verticalArrangement = Arrangement.Top,
            ) {
                // alça: área de toque inteira de 44 dp, abre e recolhe
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Espaco.alvo)
                        .clickable(role = Role.Button, onClickLabel = if (aberta) "Recolher" else "Abrir") { aoMudarFolha(!aberta) }
                        .semantics { contentDescription = if (aberta) "Lista de postos aberta" else "Lista de postos recolhida" },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(40.dp, 4.dp).background(c.linhaForte, Raio.pilula)) }

                Column(verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                if (!aberta) {
                    // recolhida: só o mais barato, numa linha
                    if (maisBarato != null) {
                        val preco = maisBarato.prices.getValue(combustivel.codigo)
                        Row(
                            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Ver o posto") { ir(Rota.Posto(maisBarato.id)) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
                        ) {
                            Column(Modifier.weight(1f)) {
                                BasicText("Mais barato perto".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
                                BasicText(nomeDoPosto(maisBarato.name), style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            BasicText(precoBomba((preco.price * 1000).roundToInt()), style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t2))
                        }
                    } else {
                        BasicText(if (carregando) "Procurando postos…" else "Nenhum posto com preço por aqui ainda.", style = Tipos.corpo.copy(color = c.tinta2))
                    }
                    return@Column
                }
                erro?.let { Aviso(it, cor = c.erro) }
                // com resultados antigos na tela, o amarelo continua no "Ir até o posto" (um só por tela)
                if (erro != null) {
                    if (maisBarato != null) BotaoLinha("Tentar de novo", aoAtualizar, Modifier.fillMaxWidth())
                    else BotaoAcao("Tentar de novo", aoAtualizar)
                }

                paraConferir?.let { p ->
                    val nome = p.stationName?.let(::nomeDoPosto)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Espaco.alvo)
                            .background(c.alerta.copy(alpha = if (c.escuro) 0.16f else 0.10f), Raio.controle)
                            .border(1.dp, c.alerta.copy(alpha = 0.5f), Raio.controle)
                            .clickable(role = Role.Button) {
                                ir(Rota.Confere(Conferir(p.id, p.stationId ?: 0, nome ?: "Posto", p.fuel ?: combustivel.codigo, p.price ?: 0.0, p.createdAt, p.score, p.requiredScore, p.author)))
                            }
                            .padding(Espaco.e2),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Espaco.e1),
                    ) {
                        BasicText(
                            "${nome?.let { "$it: " } ?: ""}${p.author?.name ?: "Um motorista"} informou ${Combustivel.doCodigo(p.fuel ?: "")?.emFrase ?: "o preço"} a ${precoBomba(((p.price ?: 0.0) * 1000).roundToInt())}. Confere?",
                            style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f),
                        )
                        // chevron da Lucide: o "voltar" espelhado aponta para a frente
                        Icone(Icones.avancar, c.tinta2)
                    }
                }

                if (maisBarato != null) {
                    val preco = maisBarato.prices.getValue(combustivel.codigo)
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Ver o posto") { ir(Rota.Posto(maisBarato.id)) },
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                            BasicText("Mais barato perto".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
                            BasicText(nomeDoPosto(maisBarato.name), style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold, fontSize = Escala.t1))
                            LinhaFonte(preco, extra = maisBarato.distanceM?.let(::distancia))
                        }
                        BasicText(precoBomba((preco.price * 1000).roundToInt()), style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t5))
                    }
                    BotaoAcao("Ir até o posto", {
                        val ok = maisBarato.location?.let { abrirNavegacao(contexto, it, nomeDoPosto(maisBarato.name)) } ?: false
                        avisoNavegacao = !ok
                    })
                    if (avisoNavegacao) Aviso("Nenhum app de mapas instalado para abrir a rota.")
                    for (p in comPreco.drop(1).take(2)) LinhaPosto(p, combustivel) { ir(Rota.Posto(p.id)) }
                } else if (!carregando && erro == null) {
                    BasicText(
                        if (postos.isEmpty()) "Nenhum posto encontrado num raio de 3 km."
                        else "Nenhum posto com preço de ${combustivel.emFrase} por aqui ainda. Toque num posto e seja o primeiro a informar.",
                        style = Tipos.corpo.copy(color = c.tinta2),
                    )
                }
                }
            }
        }
    }
}

private tailrec fun Context.acharAtividade(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.acharAtividade()
    else -> null
}

/** Abre a página do app nas configurações do Android (permissões). */
private fun abrirConfiguracoesDoApp(contexto: Context) {
    runCatching {
        contexto.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** Quanto (px) arrastar a folha para ela abrir ou recolher. */
private const val LIMIAR_ARRASTO = 40f

private fun subtituloMapa(total: Int, comPreco: Int, carregando: Boolean) = when {
    carregando -> "Procurando postos perto de você…"
    total == 0 -> "Preços de hoje perto de você"
    else -> "${plural(total, "posto perto", "postos perto")} · $comPreco com preço"
}

@Composable
private fun LinhaPosto(p: Posto, combustivel: Combustivel, aoTocar: () -> Unit) {
    val c = Corrida.cores
    val preco = p.prices[combustivel.codigo]
    Row(
        Modifier.fillMaxWidth().heightIn(min = Espaco.e6).clickable(role = Role.Button, onClick = aoTocar),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(nomeDoPosto(p.name), style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
            if (preco != null) LinhaFonte(preco, extra = p.distanceM?.let(::distancia))
            else BasicText(listOfNotNull(nomeDaBandeira(p.brand), p.distanceM?.let(::distancia)).joinToString(" · "), style = Tipos.rotulo.copy(color = c.tinta2))
        }
        preco?.let { BasicText(precoBomba((it.price * 1000).roundToInt()), style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t2)) }
    }
}
