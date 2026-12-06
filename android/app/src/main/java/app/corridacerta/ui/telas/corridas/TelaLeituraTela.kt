package app.corridacerta.ui.telas.corridas

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import app.corridacerta.BuildConfig
import app.corridacerta.tela.leituraTelaLigada
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.tema.Corrida as Tema
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos

/**
 * Sinal da oferta pela tela (M4, beta): explica o que é lido, o que nunca é
 * lido, se está ligado e leva às configurações de acessibilidade do Android.
 */
@Composable
fun TelaLeituraTela(aoVoltar: () -> Unit, aoSimular: () -> Unit) {
    val c = Tema.cores
    val contexto = LocalContext.current
    var ligada by remember { mutableStateOf(leituraTelaLigada(contexto)) }
    fun podeAvisar() = android.os.Build.VERSION.SDK_INT < 33 ||
        androidx.core.content.ContextCompat.checkSelfPermission(contexto, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
    var avisos by remember { mutableStateOf(podeAvisar()) }
    val pedirAvisos = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { avisos = it }
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { ligada = leituraTelaLigada(contexto); avisos = podeAvisar() } }
        ciclo.lifecycle.addObserver(obs)
        onDispose { ciclo.lifecycle.removeObserver(obs) }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar", aoVoltar)
        Moldura(
            "Registro · pela tela · beta", "Ver se a oferta compensa",
            "O app só avisa: aceitar ou recusar é com você",
            fim = "?",
        )
        BasicText(
            "Quando a oferta aparece na Uber, 99, iFood ou inDrive, chega um aviso dizendo se ela compensa pelo custo do seu veículo, mesmo com o app fechado. Se você aceitar no app da plataforma, a corrida fica em \"a conferir\" para você confirmar com um toque.",
            style = Tipos.corpo.copy(color = c.tinta2),
        )

        // exemplo do aviso, com os três sinais
        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            listOf(
                Triple(app.corridacerta.dados.Sinal.Compensou, "Essa corrida compensa", "Uber · R$ 18,40 · 7,5 km · R$ 2,45/km · sobra R$ 12,77"),
                Triple(app.corridacerta.dados.Sinal.Perto, "Essa corrida deve ser avaliada", "99 · R$ 14,00 · 7,5 km · R$ 1,87/km"),
                Triple(app.corridacerta.dados.Sinal.NaoCompensou, "Essa corrida não compensa", "Uber · R$ 9,00 · 7,5 km · R$ 1,20/km"),
            ).forEach { (sinal, titulo, texto) ->
                Row(
                    Modifier.fillMaxWidth().background(c.rebaixo, Raio.card).border(1.dp, c.linha, Raio.card).padding(Espaco.e2),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
                ) {
                    FormaDoSinal(sinal, 32.dp)
                    Column {
                        BasicText(titulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
                        BasicText(texto, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
                    }
                }
            }
        }

        Lista("O que ele lê", true, listOf("Só a tela dos apps da Uber, 99, iFood e inDrive", "Valor da oferta, km e minutos até o embarque e da viagem"))
        Lista("O que ele nunca faz", false, listOf("Ler qualquer outro app (banco, WhatsApp, e-mail)", "Tocar em Aceitar ou Recusar por você", "Mandar o que leu para fora do celular", "Gastar bateria parado: só acorda quando a tela da plataforma muda, sem GPS e sem serviço fixo"))

        if (!avisos) {
            Aviso("Para receber \"Essa corrida compensa\" com o app fechado, permita os avisos do Corrida Certa.")
            BotaoLinha("Permitir avisos", { if (android.os.Build.VERSION.SDK_INT >= 33) pedirAvisos.launch(android.Manifest.permission.POST_NOTIFICATIONS) }, Modifier.fillMaxWidth())
        }
        if (ligada) {
            Aviso("Leitura pela tela ligada. Na próxima oferta chega o aviso \"Essa corrida compensa\" (ou não), mesmo com o app fechado. Se você aceitar, ela fica em \"a conferir\".", cor = c.ok)
            BotaoLinha("Desligar nas configurações do Android", { abrir(contexto) }, Modifier.fillMaxWidth())
        } else {
            Column(
                Modifier.fillMaxWidth().background(c.rebaixo, Raio.card).padding(Espaco.e2),
                verticalArrangement = Arrangement.spacedBy(Espaco.meio),
            ) {
                BasicText("Como ligar".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
                listOf(
                    "Toque em \"Abrir configurações do Android\"",
                    "Em Acessibilidade, abra \"Corrida Certa · sinal da oferta\" e ative",
                    "Volte: esta tela mostra que ficou ligado",
                ).forEachIndexed { i, t -> BasicText("${i + 1}. $t", style = Tipos.corpo.copy(color = c.tinta)) }
            }
            BotaoAcao("Abrir configurações do Android", { abrir(contexto) })
        }
        SecaoCaptura()
        BasicText(
            "Beta: as plataformas mudam as telas sem aviso. Se o sinal não aparecer ou ler errado, os números da oferta continuam valendo; o app é atualizado para ler de novo.",
            style = Tipos.corpo.copy(color = c.tinta2),
        )
        if (app.corridacerta.util.ModoTeste.ligado) {
            BotaoLinha("Simular uma oferta (teste)", aoSimular, Modifier.fillMaxWidth())
        }
    }
}

/**
 * Ajudar a calibrar: guarda os textos das telas das plataformas (sem nomes
 * nem endereços) num arquivo que a pessoa exporta e manda para quem quiser.
 */
@Composable
private fun SecaoCaptura() {
    val c = Tema.cores
    val contexto = LocalContext.current
    val escopo = androidx.compose.runtime.rememberCoroutineScope()
    var ligada by remember { mutableStateOf(app.corridacerta.tela.Capturas.ligada(contexto)) }
    var quantas by remember { mutableStateOf(app.corridacerta.tela.Capturas.quantas(contexto)) }
    var confirmarApagar by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    // a contagem sobe enquanto a pessoa roda: confere ao voltar para a tela
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) quantas = app.corridacerta.tela.Capturas.quantas(contexto) }
        ciclo.lifecycle.addObserver(obs)
        onDispose { ciclo.lifecycle.removeObserver(obs) }
    }
    val salvar = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        escopo.launch {
            aviso = runCatching {
                val telas = app.corridacerta.tela.Capturas.ler(contexto)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contexto.contentResolver.openOutputStream(uri)?.use { it.write(app.corridacerta.dados.Captura.exportar(telas).toByteArray()) }
                }
                "Arquivo salvo com ${app.corridacerta.util.plural(telas.size, "tela", "telas")}. Mande para quem cuida do app."
            }.getOrElse { "Não deu para salvar o arquivo. Tente de novo." }
        }
    }
    Column(
        Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e1),
    ) {
        BasicText("Ajudar a calibrar a leitura".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
        BasicText(
            "Guarda no celular os textos das telas da Uber, 99, iFood e inDrive. Nomes, ruas e bairros viram \"•••\": ficam só valores, km, minutos e as palavras da oferta. Nada é enviado: você exporta o arquivo e decide para quem mandar.",
            style = Tipos.corpo.copy(color = c.tinta2),
        )
        Row(
            Modifier.fillMaxWidth().heightIn(min = Espaco.alvo)
                .toggleable(ligada, role = androidx.compose.ui.semantics.Role.Switch) { novo -> ligada = novo; app.corridacerta.tela.Capturas.ligar(contexto, novo) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
        ) {
            BasicText(if (ligada) "Captura ligada" else "Captura desligada", Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
            // chave ligada em tinta com bolinha em fundo (DESIGN 4): nunca amarela
            Box(
                Modifier.size(width = 52.dp, height = 32.dp).background(if (ligada) c.tinta else c.rebaixo, Raio.pilula).border(1.dp, if (ligada) c.tinta else c.linhaForte, Raio.pilula).padding(4.dp),
                contentAlignment = if (ligada) Alignment.CenterEnd else Alignment.CenterStart,
            ) { Box(Modifier.size(24.dp).background(if (ligada) c.fundo else c.tinta3, Raio.pilula)) }
        }
        BasicText(
            when (quantas) { 0 -> "Nenhuma tela guardada ainda."; else -> "${app.corridacerta.util.plural(quantas, "tela guardada", "telas guardadas")} (fica com as últimas ${app.corridacerta.dados.Captura.MAXIMO})." },
            style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo),
        )
        if (quantas > 0) {
            BotaoLinha("Exportar arquivo", { salvar.launch("corrida-certa-telas-${java.time.LocalDate.now()}.txt") }, Modifier.fillMaxWidth())
            if (!confirmarApagar) {
                BotaoLinha("Apagar as telas guardadas", { confirmarApagar = true }, Modifier.fillMaxWidth())
            } else {
                Aviso("Apagar as ${app.corridacerta.util.plural(quantas, "tela", "telas")} guardadas? Não dá para desfazer.", cor = c.erro)
                Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                    BotaoLinha("Cancelar", { confirmarApagar = false }, Modifier.weight(1f))
                    BotaoLinha("Apagar", { app.corridacerta.tela.Capturas.apagar(contexto); quantas = 0; confirmarApagar = false; aviso = "Telas apagadas." }, Modifier.weight(1f))
                }
            }
        }
        aviso?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta2)) }
    }
}

@Composable
private fun Lista(titulo: String, bom: Boolean, itens: List<String>) {
    val c = Tema.cores
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        BasicText(titulo.uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
        itens.forEach { t ->
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                Icone(if (bom) Icones.ok else Icones.fechar, if (bom) c.ok else c.erro, tamanho = 20.dp)
                BasicText(t, style = Tipos.corpo.copy(color = c.tinta))
            }
        }
    }
}

private fun abrir(contexto: android.content.Context) {
    runCatching { contexto.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Só no app de debug: uma tela no formato de oferta de plataforma, para testar
 * a leitura, o aviso e o registro da corrida aceita sem o app da Uber. Os números mudam a cada toque.
 */
@Composable
fun TelaSimuladorOferta(aoVoltar: () -> Unit) {
    val c = Tema.cores
    val ofertas = listOf(
        listOf("R$ 18,40", "4 min (1,2 km) de distância", "Viagem de 15 min (6,3 km)"),
        listOf("R$ 9,00", "6 min (2,4 km) de distância", "Viagem de 12 min (5,1 km)"),
        listOf("R$ 13,10", "3 min (0,9 km) de distância", "Viagem de 14 min (6,0 km)"),
    )
    var i by remember { mutableStateOf(0) }
    var aceita by remember { mutableStateOf(false) }
    val o = ofertas[i % ofertas.size]
    if (aceita) {
        // como a plataforma mostra depois de aceitar: o leitor manda a oferta para "a conferir"
        Column(Modifier.fillMaxSize().padding(Espaco.e2), verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
            BotaoIcone(Icones.voltar, "Voltar", aoVoltar)
            BasicText("Simulador de oferta (só no app de teste)", style = Tipos.rotulo.copy(color = c.tinta3))
            Box(Modifier.weight(1f))
            Column(
                Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e3),
                verticalArrangement = Arrangement.spacedBy(Espaco.e1),
            ) {
                BasicText("Encontro com Ana", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
                BasicText("A caminho do passageiro", style = Tipos.corpo.copy(color = c.tinta2))
                BasicText("Rua Augusta, 1200", style = Tipos.corpo.copy(color = c.tinta2))
            }
            BotaoLinha("Nova oferta", { aceita = false; i++ }, Modifier.fillMaxWidth())
        }
        return
    }
    Column(
        Modifier.fillMaxSize().padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        BotaoIcone(Icones.voltar, "Voltar", aoVoltar)
        BasicText("Simulador de oferta (só no app de teste)", style = Tipos.rotulo.copy(color = c.tinta3))
        Box(Modifier.weight(1f))
        Column(
            Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linhaForte, Raio.card).padding(Espaco.e3),
            verticalArrangement = Arrangement.spacedBy(Espaco.e1),
        ) {
            BasicText("UberX · Nova viagem", style = Tipos.corpo.copy(color = c.tinta2))
            BasicText(o[0], style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t5))
            BasicText(o[1], style = Tipos.corpo.copy(color = c.tinta))
            BasicText("Rua Augusta, 1200", style = Tipos.corpo.copy(color = c.tinta2))
            BasicText(o[2], style = Tipos.corpo.copy(color = c.tinta))
            BasicText("Av. Paulista, 1578", style = Tipos.corpo.copy(color = c.tinta2))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BotaoLinha("Outra oferta", { i++ }, Modifier.weight(1f))
            Box(Modifier.weight(1f).heightIn(min = Espaco.alvo).background(c.acao, Raio.controle).clickable(role = androidx.compose.ui.semantics.Role.Button) { aceita = true }, contentAlignment = Alignment.Center) {
                BasicText("Aceitar", style = Tipos.corpo.copy(color = c.fundo, fontWeight = FontWeight.Bold))
            }
        }
    }
}
