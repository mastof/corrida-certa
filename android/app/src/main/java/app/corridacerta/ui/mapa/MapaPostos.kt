package app.corridacerta.ui.mapa

import android.graphics.PointF
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.key
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.corridacerta.dados.Ponto
import app.corridacerta.dados.Posto
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.nomeDoPosto
import app.corridacerta.util.precoBomba
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.roundToInt

/**
 * Mapa (MapLibre + OpenFreeMap) com os pinos dos postos desenhados em Compose por cima:
 * bomba de combustível + preço, com a haste apontando o lugar exato; o mais barato em
 * tinta cheia, os outros em superfície, sem preço só a bomba. Toque no pino abre o posto.
 */
@Composable
fun MapaPostos(
    centro: Ponto,
    eu: Ponto?,
    postos: List<Posto>,
    combustivel: String,
    maisBaratoId: Int?,
    aoTocarPosto: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Altura (px) do que cobre o mapa embaixo: o centro do mapa sobe essa metade. */
    folgaInferiorPx: Int = 0,
    /** Onde a câmera estava da última vez (ao voltar de um posto, o mapa volta igual). */
    cameraSalva: CameraPosition? = null,
    aoPararCamera: (CameraPosition) -> Unit = {},
) {
    val contexto = LocalContext.current
    val cores = Corrida.cores
    val densidade = LocalDensity.current
    val ciclo = LocalLifecycleOwner.current.lifecycle
    var mapa by remember { mutableStateOf<MapLibreMap?>(null) }
    // muda a cada movimento da câmera: força recalcular a posição dos pinos
    var versaoCamera by remember { mutableIntStateOf(0) }
    val salvarCamera by androidx.compose.runtime.rememberUpdatedState(aoPararCamera)
    // a câmera salva vale só para a primeira posição; um centro novo depois volta para você
    var usarCameraSalva by remember { mutableStateOf(cameraSalva != null) }

    val mapView = remember {
        MapLibre.getInstance(contexto)
        MapView(contexto).apply {
            onCreate(null)
            getMapAsync { m ->
                m.uiSettings.apply {
                    isLogoEnabled = false
                    isAttributionEnabled = false // crédito desenhado por nós, sempre visível
                    isRotateGesturesEnabled = false
                    isTiltGesturesEnabled = false
                    isCompassEnabled = false
                }
                m.cameraPosition = CameraPosition.Builder().target(LatLng(centro.lat, centro.lng)).zoom(ZOOM_INICIAL).build()
                m.addOnCameraMoveListener { versaoCamera++ }
                m.addOnCameraIdleListener { versaoCamera++; salvarCamera(m.cameraPosition) }
                mapa = m
            }
        }
    }

    // estilo acompanha o tema (claro/escuro)
    LaunchedEffect(mapa, cores.escuro) {
        mapa?.setStyle(Style.Builder().fromJson(EstiloMapa.json(cores))) { versaoCamera++ }
    }
    // centro novo (outra busca): volta para você no zoom inicial
    LaunchedEffect(mapa, centro) {
        val m = mapa ?: return@LaunchedEffect
        val salva = cameraSalva
        if (usarCameraSalva && salva != null) {
            usarCameraSalva = false
            m.cameraPosition = salva
            versaoCamera++
            return@LaunchedEffect
        }
        usarCameraSalva = false
        m.cameraPosition = CameraPosition.Builder()
            .target(LatLng(centro.lat, centro.lng))
            .zoom(ZOOM_INICIAL)
            .padding(0.0, 0.0, 0.0, folgaInferiorPx.toDouble())
            .build()
        versaoCamera++
    }
    // a folha de baixo abriu ou recolheu: só ajusta a margem, sem perder onde a pessoa arrastou o mapa
    LaunchedEffect(mapa, folgaInferiorPx) {
        mapa?.easeCamera(CameraUpdateFactory.paddingTo(0.0, 0.0, 0.0, folgaInferiorPx.toDouble()), 250)
        versaoCamera++
    }

    DisposableEffect(ciclo) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        ciclo.addObserver(obs)
        onDispose {
            ciclo.removeObserver(obs)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    BoxWithConstraints(modifier.clipToBounds().background(cores.rebaixo)) {
        AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize())

        val m = mapa
        if (m != null) {
            @Suppress("UNUSED_EXPRESSION") versaoCamera // lido para recompor quando a câmera mexe
            fun naTela(p: Ponto): PointF = m.projection.toScreenLocation(LatLng(p.lat, p.lng))
            val visiveis = postos.mapNotNull { posto ->
                val pt = naTela(posto.location ?: return@mapNotNull null)
                if (pt.x < -80 || pt.y < -40 || pt.x > constraints.maxWidth + 80 || pt.y > constraints.maxHeight + 40) null else posto to pt
            }
            val porId = visiveis.associate { it.first.id to it.first }
            val arrumados = arrumarPinos(
                visiveis.map { (posto, pt) ->
                    CandidatoPino(posto.id, pt.x, pt.y, posto.prices[combustivel]?.let { (it.price * 1000).roundToInt() }, posto.id == maisBaratoId)
                },
                with(densidade) { TamanhoPino(76.dp.toPx(), 42.dp.toPx(), 26.dp.toPx(), 36.dp.toPx(), 2.dp.toPx()) },
            )
            // ordem de desenho = ordem de colocação: bolinhas, pinos (o mais barato por cima) e "você" no topo
            val pontos = arrumados.map { PointF(it.candidato.x, it.candidato.y) } + listOfNotNull(eu?.let { naTela(it) })
            val pelaBase = arrumados.map { it.forma == FormaPino.Completo } + listOfNotNull(eu?.let { false })

            CamadaDePinos(pontos, pelaBase, Modifier.matchParentSize()) {
                for (a in arrumados) {
                    val posto = porId.getValue(a.candidato.id)
                    val texto = a.candidato.preco?.let { precoBomba(it) }
                    val nome = nomeDoPosto(posto.name)
                    val descricao = when {
                        texto == null -> "$nome: sem preço, toque para informar"
                        a.candidato.barato -> "$nome: R$ $texto, o mais barato"
                        else -> "$nome: R$ $texto"
                    }
                    key(posto.id) {
                        if (a.forma == FormaPino.Completo) PinoPosto(texto, a.candidato.barato, descricao) { aoTocarPosto(posto.id) }
                        else BolinhaPosto(texto != null, descricao) { aoTocarPosto(posto.id) }
                    }
                }
                eu?.let {
                    Box(
                        Modifier
                            .size(18.dp)
                            .background(cores.info, CircleShape)
                            .border(3.dp, cores.superficie, CircleShape)
                            .semantics { contentDescription = "Você está aqui" },
                    )
                }
            }
        }

        BasicText(
            EstiloMapa.CREDITO,
            style = Tipos.rotulo.copy(color = cores.tinta, letterSpacing = Tipos.corpo.letterSpacing, fontWeight = FontWeight.Normal),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(Espaco.e1)
                .background(cores.fundo.copy(alpha = 0.9f), Raio.controle)
                .padding(horizontal = Espaco.meio, vertical = 2.dp),
        )
    }
}

/** Zoom que mostra mais ou menos o raio de 3 km na área do mapa. */
private const val ZOOM_INICIAL = 13.3

/**
 * Pino do posto: a bomba de combustível (Lucide) e, quando há, o preço, numa
 * pílula; embaixo, a haste e um ponto que marcam o lugar exato. O mais barato
 * vai em tinta cheia; sem preço, só a bomba num círculo menor. Sombra curta: o
 * pino flutua sobre o mapa. Área de toque de pelo menos 44 dp.
 */
@Composable
private fun PinoPosto(texto: String?, barato: Boolean, descricao: String, aoTocar: () -> Unit) {
    val cores = Corrida.cores
    val fundo = if (barato) cores.tinta else cores.superficie
    val borda = if (barato) cores.tinta else cores.linhaForte
    val tinta = if (barato) cores.fundo else if (texto == null) cores.tinta2 else cores.tinta
    val haste = if (barato) cores.tinta else cores.tinta2
    Box(
        Modifier
            .widthIn(min = Espaco.alvo)
            .heightIn(min = Espaco.alvo)
            .clickable(role = Role.Button, onClick = aoTocar)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (texto != null) {
                Row(
                    Modifier
                        .shadow(3.dp, Raio.pilula)
                        .background(fundo, Raio.pilula)
                        .border(1.dp, borda, Raio.pilula)
                        .padding(start = 7.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icone(Icones.combustivel, tinta, tamanho = 15.dp)
                    BasicText(texto, style = Tipos.numero.copy(fontSize = Escala.corpo, fontWeight = FontWeight.Bold, color = tinta))
                }
            } else {
                Box(
                    Modifier.shadow(2.dp, CircleShape).size(24.dp).background(fundo, CircleShape).border(1.dp, borda, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icone(Icones.combustivel, tinta, tamanho = 14.dp) }
            }
            Box(Modifier.width(2.dp).height(if (texto != null) 7.dp else 5.dp).background(haste))
            Box(Modifier.size(5.dp).background(haste, CircleShape))
        }
    }
}

/**
 * Posto que não coube como pino (um pino mais importante ocupa o espaço):
 * bolinha no lugar exato, ainda tocável. Com preço, aro em tinta; sem preço,
 * menor e apagada. Aproximar o mapa transforma de volta em pino.
 */
@Composable
private fun BolinhaPosto(comPreco: Boolean, descricao: String, aoTocar: () -> Unit) {
    val cores = Corrida.cores
    Box(
        Modifier
            .size(Espaco.alvo)
            .clickable(role = Role.Button, onClick = aoTocar)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) {
        if (comPreco) Box(Modifier.shadow(2.dp, CircleShape).size(13.dp).background(cores.superficie, CircleShape).border(3.dp, cores.tinta, CircleShape))
        else Box(Modifier.size(9.dp).background(cores.tinta2, CircleShape).border(1.5.dp, cores.superficie, CircleShape))
    }
}

/**
 * Posiciona o i-ésimo filho em pontos[i] (pixels do MapView): pela base (ponta
 * da haste do pino) quando pelaBase[i], senão pelo centro (bolinhas e "você").
 * Layout próprio para a área de toque ir junto com o desenho; a ordem dos
 * filhos é a ordem de desenho (o último fica por cima).
 */
@Composable
private fun CamadaDePinos(pontos: List<PointF>, pelaBase: List<Boolean>, modifier: Modifier, conteudo: @Composable () -> Unit) {
    Layout(conteudo, modifier) { filhos, restricoes ->
        val medidos = filhos.map { it.measure(restricoes.copy(minWidth = 0, minHeight = 0)) }
        layout(restricoes.maxWidth, restricoes.maxHeight) {
            medidos.forEachIndexed { i, p ->
                val pt = pontos.getOrNull(i) ?: return@forEachIndexed
                val y = if (pelaBase.getOrElse(i) { false }) pt.y - p.height else pt.y - p.height / 2f
                p.place((pt.x - p.width / 2f).roundToInt(), y.roundToInt())
            }
        }
    }
}
