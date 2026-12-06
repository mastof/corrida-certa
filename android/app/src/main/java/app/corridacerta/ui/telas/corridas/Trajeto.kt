package app.corridacerta.ui.telas.corridas

import androidx.compose.runtime.saveable.rememberSaveable
import android.Manifest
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.Lugar
import app.corridacerta.dados.Particular
import app.corridacerta.dados.Ponto
import app.corridacerta.dados.Trajeto
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.tema.Corrida as Tema
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Espera a pessoa parar de digitar antes de buscar (regra do Nominatim: nada de buscar a cada tecla). */
private const val ESPERA_MS = 800L

/**
 * Corrida particular (sem aplicativo): a pessoa diz de onde saiu (A) e para
 * onde foi (B); o app calcula os km e o tempo pela rua e preenche os campos,
 * que continuam editáveis. Sem rota disponível, estima em linha reta e avisa.
 */
@Composable
fun TrajetoParticular(dep: Dependencias, aoCalcular: (Trajeto) -> Unit) {
    val c = Tema.cores
    val escopo = rememberCoroutineScope()
    // os dois endereços sobrevivem ao girar o celular (o km e os minutos já sobreviviam)
    var a by rememberSaveable(stateSaver = app.corridacerta.ui.telas.combustivel.salvarComoJson(Lugar.serializer())) { mutableStateOf<Lugar?>(null) }
    var b by rememberSaveable(stateSaver = app.corridacerta.ui.telas.combustivel.salvarComoJson(Lugar.serializer())) { mutableStateOf<Lugar?>(null) }
    var perto by remember { mutableStateOf<Ponto?>(null) }
    var trajeto by remember { mutableStateOf<Trajeto?>(null) }
    var calculando by remember { mutableStateOf(false) }
    var localizando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    // qual ponto está sendo acertado no mapa ("A" ou "B"); null = nenhum
    var ajustando by remember { mutableStateOf<String?>(null) }

    fun usarOndeEstou() {
        escopo.launch {
            localizando = true
            aviso = null
            val p = dep.localizacao.atual()
            if (p == null) {
                aviso = "Não deu para achar onde você está. Digite o endereço de saída."
            } else {
                perto = p
                a = Lugar(dep.geocodificador?.nomeDe(p) ?: "Onde você está", "sua localização agora", p)
            }
            localizando = false
        }
    }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) usarOndeEstou() else aviso = "Sem a localização, digite o endereço de saída."
    }

    // sem localização na mão: a última conhecida ajuda a priorizar endereços da cidade
    LaunchedEffect(Unit) { if (dep.localizacao.temPermissao()) perto = dep.localizacao.atual() }

    LaunchedEffect(a, b) {
        val pa = a?.ponto
        val pb = b?.ponto
        if (pa == null || pb == null) { trajeto = null; return@LaunchedEffect }
        calculando = true
        val t = Particular.calcular(dep.rotas, pa, pb)
        trajeto = t
        calculando = false
        aoCalcular(t)
    }

    Column(
        Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        BasicText("Trajeto".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
        CampoEndereco("A", "De onde saiu", a, perto, dep, aoEscolher = { a = it }, aoAjustar = { ajustando = "A" })
        if (a == null) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).clickable(role = Role.Button, enabled = !localizando) {
                    if (dep.localizacao.temPermissao()) usarOndeEstou()
                    else pedirPermissao.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicText(if (localizando) "Procurando onde você está…" else "Usar onde estou agora", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
            }
        }
        CampoEndereco("B", "Para onde foi", b, perto ?: a?.ponto, dep, aoEscolher = { b = it }, aoAjustar = { ajustando = "B" })

        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
            aviso?.let { BasicText(it, style = Tipos.corpo.copy(color = c.erro)) }
            val t = trajeto
            when {
                calculando -> BasicText("Calculando o caminho…", style = Tipos.corpo.copy(color = c.tinta2))
                t != null && t.pelaRua -> BasicText(
                    "${km(t.km)} km${t.minutos?.let { " · $it min" } ?: ""} pela rua · já preenchidos abaixo",
                    style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold),
                )
                t != null -> BasicText(
                    "Cerca de ${km(t.km)} km, estimados em linha reta (o cálculo pela rua não respondeu). Confira os km e os minutos abaixo.",
                    style = Tipos.corpo.copy(color = c.acaoTinta),
                )
                else -> BasicText(
                    "O endereço vai para o OpenStreetMap só para achar o lugar; o extrato guarda os km, não o endereço.",
                    style = Tipos.corpo.copy(color = c.tinta2),
                )
            }
        }
    }

    ajustando?.let { marca ->
        val atual = if (marca == "A") a else b
        val inicio = atual?.ponto ?: (if (marca == "B") a?.ponto else null) ?: perto ?: CENTRO_PADRAO
        AjustarNoMapa(dep, marca, inicio, aoFechar = { ajustando = null }) { lugar ->
            if (marca == "A") a = lugar else b = lugar
            ajustando = null
        }
    }
}

/** Sem localização nem endereço ainda: começa no centro de São Paulo. */
private val CENTRO_PADRAO = Ponto(-23.5505, -46.6333)

/**
 * Tela cheia com o mapa e o pino no meio. Quando o mapa para, o app procura o
 * nome da rua sob o pino (uma busca por parada, respeitando o Nominatim).
 */
@Composable
private fun AjustarNoMapa(dep: Dependencias, marca: String, inicio: Ponto, aoFechar: () -> Unit, aoConfirmar: (Lugar) -> Unit) {
    val c = Tema.cores
    var ponto by remember { mutableStateOf(inicio) }
    var nome by remember { mutableStateOf<String?>(null) }
    var buscando by remember { mutableStateOf(false) }
    LaunchedEffect(ponto) {
        buscando = true
        // o nome da rua anterior não vale para o ponto novo: confirmar agora salva "Ponto marcado no mapa"
        nome = null
        delay(700)
        nome = dep.geocodificador?.nomeDe(ponto)
        buscando = false
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = aoFechar,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(c.fundo).systemBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Espaco.e1, vertical = Espaco.e1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                app.corridacerta.ui.telas.combustivel.BotaoIcone(app.corridacerta.ui.componentes.Icones.fechar, "Fechar sem mudar", aoFechar)
                Column(Modifier.weight(1f)) {
                    BasicText(if (marca == "A") "Ajuste de onde saiu" else "Ajuste para onde foi", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
                    BasicText("Arraste o mapa até o pino ficar no lugar certo", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
                }
            }
            app.corridacerta.ui.mapa.MapaEscolher(inicio, marca, aoParar = { ponto = it }, modifier = Modifier.weight(1f).fillMaxWidth())
            Column(
                Modifier.fillMaxWidth().background(c.superficie).drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                    .padding(Espaco.e2),
                verticalArrangement = Arrangement.spacedBy(Espaco.e2),
            ) {
                Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    BasicText(if (marca == "A") "PONTO A" else "PONTO B", style = Tipos.rotulo.copy(color = c.tinta3))
                    BasicText(
                        when { buscando -> "Procurando o endereço…"; nome != null -> nome!!; else -> "Ponto marcado no mapa" },
                        style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold),
                    )
                }
                app.corridacerta.ui.componentes.BotaoAcao("Confirmar local", {
                    aoConfirmar(Lugar(nome ?: "Ponto marcado no mapa", "ajustado no mapa", ponto))
                })
            }
        }
    }
}

/** Campo de endereço com sugestões: digita, espera, escolhe da lista. */
@Composable
private fun CampoEndereco(marca: String, rotulo: String, escolhido: Lugar?, perto: Ponto?, dep: Dependencias, aoEscolher: (Lugar?) -> Unit, aoAjustar: () -> Unit) {
    val c = Tema.cores
    var texto by remember { mutableStateOf("") }
    var sugestoes by remember { mutableStateOf<List<Lugar>>(emptyList()) }
    var estado by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(texto, escolhido) {
        if (escolhido != null || texto.trim().length < 3) { sugestoes = emptyList(); estado = null; return@LaunchedEffect }
        delay(ESPERA_MS)
        estado = "Buscando…"
        val r = dep.geocodificador?.buscar(texto, perto)
        sugestoes = r.orEmpty()
        estado = when {
            r == null -> "Sem conexão com a busca de endereços. Tente de novo."
            r.isEmpty() -> "Nada encontrado. Tente rua e número, ou o nome do lugar e o bairro."
            else -> null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            Box(
                Modifier.size(28.dp).background(if (marca == "A") c.tinta else c.info, Raio.pilula),
                contentAlignment = Alignment.Center,
            ) { BasicText(marca, style = Tipos.corpo.copy(color = c.fundo, fontWeight = FontWeight.Bold)) }
            BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta2))
        }
        if (escolhido != null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(start = Espaco.e2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = Espaco.e1)) {
                    BasicText(escolhido.nome, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
                    if (escolhido.detalhe.isNotBlank()) BasicText(escolhido.detalhe, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
                }
                Box(
                    Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button) { texto = ""; aoEscolher(null) }.padding(horizontal = Espaco.e2),
                    contentAlignment = Alignment.Center,
                ) { BasicText("Trocar", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold)) }
            }
            Box(Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClick = aoAjustar), contentAlignment = Alignment.CenterStart) {
                BasicText("Ajustar no mapa", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
            }
        } else {
            BasicTextField(
                value = texto,
                onValueChange = { texto = it.take(120) },
                singleLine = true,
                textStyle = Tipos.corpo.copy(color = c.tinta, fontSize = Escala.t1),
                cursorBrush = SolidColor(c.tinta),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$rotulo: endereço" },
                decorationBox = { campo ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(horizontal = Espaco.e2),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (texto.isEmpty()) BasicText("Rua e número ou lugar", style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.t1), maxLines = 1)
                        campo()
                    }
                },
            )
            estado?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo)) }
            if (sugestoes.isEmpty()) {
                Box(Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClick = aoAjustar), contentAlignment = Alignment.CenterStart) {
                    BasicText("Marcar no mapa", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
                }
            }
            if (sugestoes.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().background(c.rebaixo, Raio.controle).border(1.dp, c.linha, Raio.controle)) {
                    sugestoes.forEachIndexed { i, l ->
                        Column(
                            Modifier.fillMaxWidth().heightIn(min = Espaco.alvo)
                                .drawBehind { if (i > 0) drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                                .clickable(role = Role.Button) { aoEscolher(l); sugestoes = emptyList() }
                                .padding(horizontal = Espaco.e2, vertical = Espaco.e1),
                        ) {
                            BasicText(l.nome, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
                            if (l.detalhe.isNotBlank()) BasicText(l.detalhe, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
                        }
                    }
                }
            }
        }
    }
}

private fun km(v: Double) = DecimalFormat("0.0", DecimalFormatSymbols(Locale.forLanguageTag("pt-BR"))).format(v)
