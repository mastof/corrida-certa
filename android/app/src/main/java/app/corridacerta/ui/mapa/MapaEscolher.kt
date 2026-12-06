package app.corridacerta.ui.mapa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.corridacerta.dados.Ponto
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * Mapa para acertar um ponto, como nos apps de corrida: o pino fica parado no
 * meio e a pessoa arrasta o mapa por baixo dele. Quando o mapa para, avisa o
 * ponto que está sob o pino.
 */
@Composable
fun MapaEscolher(inicio: Ponto, marca: String, aoParar: (Ponto) -> Unit, modifier: Modifier = Modifier) {
    val contexto = LocalContext.current
    val cores = Corrida.cores
    val ciclo = LocalLifecycleOwner.current.lifecycle
    var mapa by remember { mutableStateOf<MapLibreMap?>(null) }
    var movendo by remember { mutableStateOf(false) }
    // o ouvinte do mapa é criado uma vez só: lê sempre o aoParar mais novo
    val aoPararAtual by rememberUpdatedState(aoParar)

    val mapView = remember {
        MapLibre.getInstance(contexto)
        MapView(contexto).apply {
            onCreate(null)
            getMapAsync { m ->
                m.uiSettings.apply {
                    isLogoEnabled = false
                    isAttributionEnabled = false
                    isRotateGesturesEnabled = false
                    isTiltGesturesEnabled = false
                    isCompassEnabled = false
                }
                m.cameraPosition = CameraPosition.Builder().target(LatLng(inicio.lat, inicio.lng)).zoom(ZOOM_RUA).build()
                m.addOnCameraMoveStartedListener { movendo = true }
                m.addOnCameraIdleListener {
                    movendo = false
                    m.cameraPosition.target?.let { aoPararAtual(Ponto(it.latitude, it.longitude)) }
                }
                mapa = m
            }
        }
    }

    LaunchedEffect(mapa, cores.escuro) {
        mapa?.setStyle(Style.Builder().fromJson(EstiloMapa.json(cores)))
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

    Box(modifier.clipToBounds().background(cores.rebaixo)) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        // o pino: círculo com a letra e uma haste; a ponta da haste é o ponto escolhido
        val subida = if (movendo) 10.dp else 0.dp
        Column(
            Modifier.align(Alignment.Center).offset(y = (-26).dp - subida).semantics { contentDescription = "Pino do ponto $marca no centro do mapa" },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(36.dp).background(if (marca == "A") cores.tinta else cores.info, Raio.pilula)
                    .border(2.dp, cores.fundo, Raio.pilula),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(marca, style = Tipos.corpo.copy(color = cores.fundo, fontWeight = FontWeight.Bold, fontSize = 16.sp))
            }
            Box(Modifier.width(3.dp).height(16.dp).background(if (marca == "A") cores.tinta else cores.info))
        }
        // sombra no chão: mostra onde o pino vai cair
        Box(Modifier.align(Alignment.Center).size(if (movendo) 6.dp else 8.dp).background(cores.tinta.copy(alpha = 0.5f), Raio.pilula))
        BasicText(
            EstiloMapa.CREDITO,
            style = Tipos.rotulo.copy(color = cores.tinta, fontWeight = FontWeight.Normal),
            modifier = Modifier.align(Alignment.TopStart).padding(Espaco.e1)
                .background(cores.fundo.copy(alpha = 0.9f), Raio.controle).padding(horizontal = Espaco.meio, vertical = 2.dp),
        )
    }
}

private const val ZOOM_RUA = 16.5
