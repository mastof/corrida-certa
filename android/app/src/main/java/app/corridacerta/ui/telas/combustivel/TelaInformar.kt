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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.corridacerta.dados.DetalhePosto
import app.corridacerta.dados.ResultadoContribuicao
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.Combustivel
import app.corridacerta.util.TecladoPreco
import app.corridacerta.util.distancia
import app.corridacerta.util.idade
import app.corridacerta.util.nomeDoPosto
import app.corridacerta.util.plural
import app.corridacerta.util.precoBomba
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

private val COMBUSTIVEIS = listOf(Combustivel.Gasolina, Combustivel.Etanol, Combustivel.Aditivada, Combustivel.DieselS10, Combustivel.Diesel, Combustivel.Gnv)

/** Informar preço: número gigante (visor da bomba) + teclado ao alcance do polegar. */
@Composable
fun TelaInformar(dep: Dependencias, postoId: Int, inicial: Combustivel, rotuloVoltar: String, voltar: () -> Unit) {
    val c = Corrida.cores
    val escopo = rememberCoroutineScope()
    var combustivel by rememberSaveable { mutableStateOf(inicial) }
    var digitos by rememberSaveable { mutableStateOf("") }
    var detalhe by remember { mutableStateOf<DetalhePosto?>(null) }
    var erroPosto by remember { mutableStateOf<String?>(null) }
    var tentativa by remember { mutableIntStateOf(0) }
    var distanciaM by remember { mutableStateOf<Int?>(null) }
    var enviando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    // salvo: girar o celular depois de enviar não mostra o teclado de novo (nem convida a reenviar)
    var resultado by rememberSaveable(stateSaver = salvarComoJson(ResultadoContribuicao.serializer())) { mutableStateOf<ResultadoContribuicao?>(null) }

    LaunchedEffect(postoId, tentativa) {
        erroPosto = null
        val d = try {
            dep.api.posto(postoId)
        } catch (e: Exception) {
            erroPosto = mensagemDeErro(e)
            return@LaunchedEffect
        }
        detalhe = d
        // a distância é só um extra: sem GPS, a tela segue sem ela
        val eu = runCatching { dep.localizacao.atual() }.getOrNull()
        val l = d.station.location
        if (eu != null && l != null) distanciaM = distanciaEntre(eu.lat, eu.lng, l.lat, l.lng)
    }

    val nome = detalhe?.station?.name?.let(::nomeDoPosto)
    val atual = detalhe?.prices?.get(combustivel.codigo)
    val valor = TecladoPreco.valor(digitos)

    fun enviar() {
        val v = valor ?: return
        if (enviando) return
        escopo.launch {
            enviando = true
            erro = null
            try {
                val onde = dep.localizacao.atual()
                if (onde == null) {
                    erro = "Não deu para saber onde você está. Ligue a localização e tente de novo."
                } else {
                    detalhe?.station?.location?.let { l -> distanciaM = distanciaEntre(onde.lat, onde.lng, l.lat, l.lng) }
                    resultado = dep.api.informarPreco(dep.conta.garantirToken(), postoId, combustivel.codigo, v, onde)
                }
            } catch (e: Exception) {
                erro = mensagemDeErro(e)
            } finally {
                enviando = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        BotaoIcone(Icones.fechar, "Cancelar e voltar", voltar)
        Moldura(
            "Informar preço",
            "Quanto está na bomba",
            listOfNotNull(nome, distanciaM?.let { "você está a ${distancia(it)}" }).joinToString(" · ")
                .ifEmpty { if (erroPosto != null) "Não deu para abrir o posto" else "Carregando…" },
            fim = "?",
        )

        val r = resultado
        if (r != null) {
            Resultado(r, rotuloVoltar, voltar)
            return@Column
        }

        // sem o posto dá para enviar igual; só faltam o nome e o preço atual
        erroPosto?.let {
            Aviso(it, cor = c.erro)
            BotaoLinha("Tentar de novo", { tentativa++ }, Modifier.fillMaxWidth())
        }

        SeletorCombustivel(COMBUSTIVEIS, combustivel, { combustivel = it; digitos = "" })

        // Visor da bomba
        Column(
            Modifier.fillMaxWidth().background(c.rebaixo, Raio.card).border(1.dp, c.linha, Raio.card)
                .padding(vertical = Espaco.e3, horizontal = Espaco.e2)
                .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = TecladoPreco.milesimos(digitos)?.let { "R$ ${precoBomba(it)} ${combustivel.porUnidade}" } ?: "Digite o preço: pelo menos 2 dígitos" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Espaco.e1),
        ) {
            BasicText("R$ ${combustivel.porUnidade}".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            BasicText(
                TecladoPreco.visor(digitos),
                style = Tipos.numero.copy(fontSize = Escala.t7, lineHeight = 1.em, letterSpacing = 0.02.em, color = if (valor != null) c.tinta else c.tinta3),
            )
            BasicText(
                (atual?.let { "No app: ${precoBomba((it.price * 1000).roundToInt())} · ${idade(it.observedAt)}" } ?: "Sem preço no app · informe primeiro").uppercase(),
                style = Tipos.rotulo.copy(color = c.tinta3),
            )
        }

        Teclado { digitos = TecladoPreco.teclar(digitos, it) }

        erro?.let { Aviso(it) }
        if (enviando) BotaoLinha("Enviando…", {}, Modifier.fillMaxWidth(), enabled = false)
        else if (valor != null) BotaoAcao("Enviar preço", ::enviar)
        else BotaoLinha("Digite pelo menos 2 dígitos do preço", {}, Modifier.fillMaxWidth(), enabled = false)

        BasicText(
            "Vale para todos depois que outros motoristas confirmarem",
            style = Tipos.corpo.copy(color = c.tinta2, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Teclado(aoTeclar: (String) -> Unit) {
    val c = Corrida.cores
    val linhas = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("limpar", "0", "apagar"))
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        for (linha in linhas) {
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                for (tecla in linha) {
                    val numero = tecla.length == 1
                    Box(
                        Modifier
                            .weight(1f)
                            // tecla do DESIGN (parte 4): 64 de altura, raio 10, fundo rebaixo, Archivo 31
                            .height(Espaco.e8)
                            .then(if (numero) Modifier.background(c.rebaixo, Raio.controle).border(1.dp, c.linha, Raio.controle) else Modifier)
                            .clickable(role = Role.Button) { aoTeclar(tecla) }
                            .semantics { contentDescription = when (tecla) { "apagar" -> "Apagar último dígito"; "limpar" -> "Limpar"; else -> tecla } },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (tecla) {
                            "apagar" -> Icone(Icones.apagar, c.tinta2, tamanho = 24.dp)
                            "limpar" -> BasicText("Limpar", style = Tipos.corpo.copy(color = c.tinta2, fontWeight = FontWeight.SemiBold))
                            else -> BasicText(tecla, style = Tipos.numero.copy(fontSize = Escala.t3, color = c.tinta))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Resultado(r: ResultadoContribuicao, rotuloVoltar: String, voltar: () -> Unit) {
    val c = Corrida.cores
    val ct = r.contribution
    val faltam = ceil(ct.requiredScore - ct.score).toInt().coerceAtLeast(1)
    val (titulo, texto) = when {
        ct.status == "confirmed" -> "Preço confirmado na hora." to "Seu nível já é Confiável: o preço vale para todos agora."
        r.result == "merged" -> "Alguém já tinha informado esse preço." to "Seu envio contou como confirmação. Falta${if (faltam == 1) "" else "m"} $faltam para valer."
        ct.suspicious -> "Enviado. Preço bem diferente do atual." to "Tudo bem se mudou: falta${if (faltam == 1) "" else "m"} ${plural(faltam, "confirmação", "confirmações")}."
        else -> "Enviado." to "Falta${if (faltam == 1) "" else "m"} $faltam confirmaç${if (faltam == 1) "ão" else "ões"} de outros motoristas. Confirmado, você ganha 10 pontos."
    }
    Column(
        Modifier.fillMaxWidth().background(c.ok.copy(alpha = if (c.escuro) 0.14f else 0.08f), Raio.card).border(1.dp, c.ok.copy(alpha = 0.5f), Raio.card).padding(Espaco.e3)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Espaco.e1),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            Icone(Icones.ok, c.ok, tamanho = 24.dp)
            BasicText(titulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold, fontSize = Escala.t1))
        }
        BasicText(texto, style = Tipos.corpo.copy(color = c.tinta2))
    }
    Spacer(Modifier.height(Espaco.e1))
    BotaoLinha(rotuloVoltar, voltar, Modifier.fillMaxWidth())
}
