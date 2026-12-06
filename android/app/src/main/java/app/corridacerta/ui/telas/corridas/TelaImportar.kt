package app.corridacerta.ui.telas.corridas

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.Achada
import app.corridacerta.dados.ImportarExtrato
import app.corridacerta.dados.LerPrint
import app.corridacerta.dados.Leitura
import app.corridacerta.dados.PARTICULAR
import app.corridacerta.dados.Previa
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import app.corridacerta.ui.tema.Corrida as Tema
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.plural
import app.corridacerta.util.reais
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DIA_HORA = DateTimeFormatter.ofPattern("dd/MM · HH:mm", Locale.forLanguageTag("pt-BR"))
private val DIA = DateTimeFormatter.ofPattern("dd/MM", Locale.forLanguageTag("pt-BR"))

/**
 * Importar extrato: o pacote de dados da plataforma (ZIP ou CSV), uma planilha,
 * ou um print da tela de ganhos. Sempre mostra a prévia antes, sem as corridas
 * que já estão no extrato. Arquivo e imagem são lidos no celular.
 */
@Composable
fun TelaImportar(dep: Dependencias, aoVoltar: () -> Unit) {
    val c = Tema.cores
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    val fuso = remember { ZoneId.systemDefault() }
    val v = remember { dep.veiculos.ler() }
    val plataformas = remember { (v?.plataformas ?: emptyList()).filter { it != PARTICULAR }.ifEmpty { listOf("Uber", "99", "iFood") } }
    var plataforma by remember { mutableStateOf(plataformas.first()) }
    var leitura by remember { mutableStateOf<Leitura?>(null) }
    var deOnde by remember { mutableStateOf("") }
    var previa by remember { mutableStateOf<Previa?>(null) }
    var lendo by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var feito by remember { mutableStateOf<String?>(null) }

    fun montarPrevia(l: Leitura, p: String) {
        escopo.launch {
            previa = null
            if (l.corridas.isEmpty()) return@launch
            aviso = try {
                val de = l.corridas.minOf { it.em }.minus(Duration.ofDays(1))
                val ate = l.corridas.maxOf { it.em }.plus(Duration.ofDays(1))
                val existentes = dep.api.corridas(dep.conta.garantirToken(), de.toString(), ate.toString())
                // as que estão em "a conferir" também contam: importar de novo não repete
                val aConferir = dep.detectadas.ler().map { it.comoCorrida() }
                previa = ImportarExtrato.previa(l.corridas, p, existentes + aConferir)
                null
            } catch (e: Exception) {
                mensagemDeErro(e)
            }
        }
    }

    fun ler(origem: String, bloco: suspend () -> Leitura) {
        escopo.launch {
            lendo = true; aviso = null; feito = null; previa = null; leitura = null
            try {
                val l = bloco()
                leitura = l
                deOnde = origem
                if (l.corridas.isEmpty()) {
                    aviso = if (origem == "print") "Não achei corridas nesse print. Tire o print da lista de viagens, com a hora e o valor de cada uma."
                    else "Não achei corridas nesse arquivo. Ele precisa ter uma coluna de data e uma de valor (o pacote de dados da plataforma tem)."
                } else montarPrevia(l, plataforma)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // o texto da exceção é técnico (e em inglês): a pessoa vê o que fazer
                aviso = if (origem == "print") "Não consegui ler esse print. Tente uma imagem nítida da tela de ganhos, sem cortar os valores."
                else "Não consegui ler esse arquivo. Use o pacote de dados da plataforma (ZIP) ou uma planilha CSV."
            } finally {
                lendo = false
            }
        }
    }

    val escolherArquivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        ler("arquivo") {
            withContext(Dispatchers.IO) {
                val nome = contexto.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                contexto.contentResolver.openInputStream(uri)?.use { ImportarExtrato.lerArquivo(nome, it, fuso) } ?: Leitura(emptyList())
            }
        }
    }
    val escolherPrint = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        ler("print") { ImportarExtrato.lerPrint(LerPrint.linhas(contexto, uri), LocalDate.now(fuso), fuso) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar", aoVoltar)
        Moldura(
            "Importar extrato · sem permissão", "De onde vêm as corridas",
            "O pacote de dados da plataforma ou um print de ganhos",
            fim = "?",
        )
        BasicText(
            "Pedir seus dados à plataforma é seu direito pela LGPD. O arquivo e o print são lidos no celular, e você vê a prévia antes de importar.",
            style = Tipos.corpo.copy(color = c.tinta2),
        )

        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BasicText("Plataforma", style = Tipos.corpo.copy(color = c.tinta2))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                plataformas.forEach { p ->
                    val on = p == plataforma
                    Box(
                        Modifier.heightIn(min = Espaco.alvo)
                            .background(if (on) c.tinta else c.superficie, Raio.pilula)
                            .border(1.dp, if (on) c.tinta else c.linhaForte, Raio.pilula)
                            .selectable(on, role = Role.RadioButton) {
                                plataforma = p
                                leitura?.let { montarPrevia(it, p) }
                            }
                            .padding(horizontal = Espaco.e2),
                        contentAlignment = Alignment.Center,
                    ) { BasicText(p, style = Tipos.corpo.copy(color = if (on) c.fundo else c.tinta2, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)) }
                }
            }
        }

        Column(Modifier.fillMaxWidth().border(1.dp, c.linhaForte, Raio.card)) {
            Origem(Icones.arquivo, "Escolher arquivo", "o pacote de dados (ZIP) ou uma planilha CSV") {
                escolherArquivo.launch(arrayOf("text/*", "application/zip", "application/x-zip-compressed", "application/vnd.ms-excel", "application/octet-stream"))
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = Espaco.e2).heightIn(min = 1.dp).background(c.linha))
            Origem(Icones.imagem, "Ler um print", "da tela de ganhos do dia ou da semana") {
                escolherPrint.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }

        if (lendo) BasicText("Lendo…", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Tipos.corpo.copy(color = c.tinta2))
        aviso?.let { Aviso(it) }
        feito?.let { Aviso(it, cor = c.ok) }

        val p = previa
        val l = leitura
        if (p != null && l != null && feito == null) {
            Previa(p, l, plataforma, deOnde, fuso)
            if (p.novas > 0) {
                BotaoAcao("Importar ${plural(p.novas, "corrida", "corridas")}", {
                    escopo.launch {
                        lendo = true
                        aviso = try {
                            val token = dep.conta.garantirToken()
                            p.comKm.forEach { a -> dep.api.salvarCorrida(token, ImportarExtrato.comoCorrida(plataforma, a)) }
                            val texto = if (deOnde == "print") "Lida de um print da tela de ganhos" else "Importada de ${l.arquivo ?: "um arquivo"}"
                            // com trava: o leitor de tela e o de notificações podem estar mexendo na fila agora
                            val novas = dep.detectadas.adicionarTodas(p.semKm.map { ImportarExtrato.comoDetectada(plataforma, it, texto) })
                            feito = buildString {
                                append(plural(p.comKm.size, "corrida entrou", "corridas entraram")).append(" no extrato")
                                if (novas > 0) append(" e ").append(plural(novas, "ficou", "ficaram")).append(" em \"a conferir\" para completar o km")
                                append(".")
                            }
                            null
                        } catch (e: Exception) {
                            mensagemDeErro(e)
                        } finally {
                            lendo = false
                        }
                    }
                })
            } else {
                BotaoLinha("Nada novo para importar", aoVoltar, Modifier.fillMaxWidth())
            }
        }
        if (feito != null) BotaoAcao("Pronto", aoVoltar)
    }
}

@Composable
private fun Origem(icone: androidx.compose.ui.graphics.vector.ImageVector, titulo: String, detalhe: String, aoTocar: () -> Unit) {
    val c = Tema.cores
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = aoTocar).padding(horizontal = Espaco.e2, vertical = Espaco.e1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        Icone(icone, c.tinta, tamanho = 24.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(titulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
            BasicText(detalhe, style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo))
        }
    }
}

@Composable
private fun Previa(p: Previa, l: Leitura, plataforma: String, deOnde: String, fuso: ZoneId) {
    val c = Tema.cores
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        BasicText("PRÉVIA · ANTES DE IMPORTAR", style = Tipos.rotulo.copy(color = c.tinta3))
        BasicText(
            buildAnnotatedString {
                append(plural(p.novas, "corrida", "corridas"))
                withStyle(SpanStyle(color = c.acaoTinta)) { append(".") }
            },
            style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t3),
        )
        val todas = l.corridas
        val periodo = if (todas.isEmpty()) "" else {
            val de = todas.minOf { it.em }.atZone(fuso).format(DIA)
            val ate = todas.maxOf { it.em }.atZone(fuso).format(DIA)
            if (de == ate) " · $de" else " · $de a $ate"
        }
        val partes = buildList {
            add("$plataforma$periodo")
            if (p.repetidas > 0) add(plural(p.repetidas, "já estava no extrato e fica", "já estavam no extrato e ficam") + " de fora")
            if (l.ignoradas > 0) add(plural(l.ignoradas, if (deOnde == "print") "linha de soma ou bônus ignorada" else "linha cancelada ou sem valor ignorada", if (deOnde == "print") "linhas de soma ou bônus ignoradas" else "linhas canceladas ou sem valor ignoradas"))
        }
        BasicText(partes.joinToString(" · ") + ".", style = Tipos.corpo.copy(color = c.tinta2))
        Column(Modifier.fillMaxWidth().background(c.rebaixo, Raio.controle).padding(horizontal = Espaco.e2)) {
            p.todas.take(6).forEachIndexed { i, a -> LinhaAchada(a, fuso, primeira = i == 0) }
            if (p.novas > 6) BasicText("e mais ${p.novas - 6}", Modifier.padding(vertical = Espaco.e1), style = Tipos.corpo.copy(color = c.tinta2))
        }
        if (p.semKm.isNotEmpty()) {
            BasicText(
                "${plural(p.semKm.size, "corrida veio", "corridas vieram")} sem km: ${if (p.semKm.size == 1) "vai" else "vão"} para \"a conferir\" no extrato, para você completar o km. Sem km não dá para saber quanto sobrou.",
                style = Tipos.corpo.copy(color = c.tinta2),
            )
        }
    }
}

@Composable
private fun LinhaAchada(a: Achada, fuso: ZoneId, primeira: Boolean) {
    val c = Tema.cores
    val km = a.km?.let { String.format(Locale.forLanguageTag("pt-BR"), "%.1f km", it) } ?: "km não veio"
    Column {
        if (!primeira) Box(Modifier.fillMaxWidth().heightIn(min = 1.dp).background(c.linha))
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("${a.em.atZone(fuso).format(DIA_HORA)} · $km", Modifier.weight(1f), style = Tipos.corpo.copy(color = if (a.km == null) c.tinta2 else c.tinta))
            BasicText(reais(a.valor), style = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t1))
        }
    }
}
