package app.corridacerta.ui.telas.combustivel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.Avaliacao
import app.corridacerta.dados.ResumoAvaliacoes
import app.corridacerta.dados.meuId
import app.corridacerta.ui.componentes.Avatar
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Estrela
import app.corridacerta.ui.componentes.Estrelas
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.LinhaAutor
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.idade
import kotlinx.coroutines.launch
import java.util.Locale

/** Mesmos ids e rótulos do backend (backend/src/domain/avaliacoes.ts). */
val ITENS_AVALIACAO = listOf(
    "pix" to "Aceita Pix",
    "calibrador" to "Calibrador funciona",
    "banheiro" to "Banheiro limpo",
    "agua_cafe" to "Água e café",
    "seguro_noite" to "Seguro à noite",
    "atendimento_rapido" to "Atendimento rápido",
)
private val NOMES_NOTA = listOf("Toque nas estrelas", "Ruim", "Fraco", "Ok", "Bom", "Ótimo")
const val COMENTARIO_MAXIMO = 280

private fun media(v: Double) = String.format(Locale.forLanguageTag("pt-BR"), "%.1f", v)

/** Seção do detalhe do posto: nota, o que destacam, comentários recentes e ações. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecaoAvaliacao(dep: Dependencias, resumo: ResumoAvaliacoes?, aoVerTodos: () -> Unit, aoAvaliar: () -> Unit) {
    val c = Corrida.cores
    val r = resumo ?: ResumoAvaliacoes()
    Column(
        Modifier.fillMaxWidth().drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
            BasicText("Avaliação dos motoristas".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            if (r.count > 0 && r.average != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                    BasicText(media(r.average), style = Tipos.numero.copy(fontSize = Escala.t5, color = c.tinta))
                    Estrelas(r.average, tamanho = 22.dp)
                }
                BasicText("${r.count} ${if (r.count == 1) "avaliação" else "avaliações"} · só de quem esteve aqui", style = Tipos.corpo.copy(color = c.tinta2))
            } else {
                BasicText("Ainda sem avaliações. A primeira pode ser a sua.", style = Tipos.corpo.copy(color = c.tinta2))
            }
        }
        if (r.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e1), verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                for (t in r.tags) {
                    Row(
                        Modifier.heightIn(min = Espaco.alvo).background(c.rebaixo, Raio.pilula).border(1.dp, c.linha, Raio.pilula).padding(horizontal = Espaco.e2),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Espaco.e1),
                    ) {
                        BasicText(t.label, style = Tipos.corpo.copy(color = c.tinta))
                        BasicText("${t.count}", style = Tipos.numero.copy(fontSize = Escala.corpo, color = c.tinta))
                    }
                }
            }
        }
        if (r.recent.isNotEmpty()) {
            Column {
                for (a in r.recent) CartaoAvaliacao(dep, a)
                if (r.count > r.recent.size) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                            .clickable(role = Role.Button, onClick = aoVerTodos),
                        contentAlignment = Alignment.CenterStart,
                    ) { BasicText(if (r.count == 1) "Ver a avaliação" else "Ver as ${r.count} avaliações", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold)) }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = Espaco.alvoCta).background(c.superficie, Raio.controle).border(1.dp, c.linhaForte, Raio.controle)
                .clickable(role = Role.Button, onClick = aoAvaliar),
            horizontalArrangement = Arrangement.spacedBy(Espaco.e1, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icone(Estrela.vazia, c.tinta, tamanho = 20.dp)
            BasicText("Avaliar este posto", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.SemiBold))
        }
    }
}

/** Um comentário: foto, nome, nível, quando, nota e texto. */
@Composable
fun CartaoAvaliacao(dep: Dependencias, a: Avaliacao, acao: (@Composable () -> Unit)? = null) {
    val c = Corrida.cores
    Row(
        Modifier.fillMaxWidth().drawBehind { drawLine(c.linha, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(vertical = Espaco.e2),
        horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        Avatar(a.author.photoUrl, a.author.name, 40.dp, dep.api::baixarFoto)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
            LinhaAutor(a.author.name, app.corridacerta.util.nivelPublico(a.author.level), idade(a.updatedAt), "nota ${a.rating}")
            if (a.tags.isNotEmpty()) BasicText(a.tags.joinToString(" · ") { it.label }, style = Tipos.corpo.copy(color = c.tinta2))
            a.comment?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta)) }
            acao?.invoke()
        }
    }
}

/** Avaliar: ficha de vistoria (nota + itens + comentário curto). Só no posto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaAvaliar(dep: Dependencias, postoId: Int, postoNome: String, voltar: () -> Unit) {
    val c = Corrida.cores
    val escopo = rememberCoroutineScope()
    var nota by rememberSaveable { mutableIntStateOf(0) }
    var itens by rememberSaveable { mutableStateOf(listOf<String>()) }
    var comentario by rememberSaveable { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    // salvo: girar o celular depois de publicar não reabre a ficha
    var feito by rememberSaveable { mutableStateOf(false) }

    fun publicar() {
        if (enviando || nota == 0) return
        escopo.launch {
            enviando = true
            erro = null
            try {
                val onde = dep.localizacao.atual()
                if (onde == null) erro = "Não deu para saber onde você está. Ligue a localização e tente de novo."
                else {
                    dep.api.avaliar(dep.conta.garantirToken(), postoId, nota, itens, comentario.trim().ifEmpty { null }, onde)
                    feito = true
                }
            } catch (e: Exception) {
                erro = mensagemDeErro(e)
            } finally {
                enviando = false
            }
        }
    }

    Column(
        // imePadding: o teclado não cobre o comentário nem o "Publicar avaliação"
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.fechar, "Fechar sem avaliar", voltar)
        Moldura("Avaliar · $postoNome", "Como foi aqui", "Sua avaliação ajuda quem roda por aqui", fim = "?")

        if (feito) {
            Aviso("Avaliação publicada. Obrigado!", cor = c.ok)
            BotaoLinha("Voltar ao posto", voltar, Modifier.fillMaxWidth())
            return@Column
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (n in 1..5) {
                    val marcada = n <= nota
                    Box(
                        Modifier.size(60.dp).selectable(selected = n == nota, role = Role.RadioButton) { nota = n }
                            .semantics { contentDescription = "$n ${if (n == 1) "estrela" else "estrelas"}, ${NOMES_NOTA[n].lowercase()}" },
                        contentAlignment = Alignment.Center,
                    ) { Icone(if (marcada) Estrela.cheia else Estrela.vazia, if (marcada) c.tinta else c.tinta3, tamanho = 44.dp) }
                }
            }
            BasicText(NOMES_NOTA[nota].uppercase(), style = Tipos.rotulo.copy(color = c.tinta3), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }

        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BasicText("O que tem aqui · marque o que vale".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e1), verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                for ((id, nome) in ITENS_AVALIACAO) {
                    val on = id in itens
                    Box(
                        Modifier.heightIn(min = Espaco.alvo)
                            .background(if (on) c.tinta else c.superficie, Raio.pilula)
                            .border(1.dp, if (on) c.tinta else c.linhaForte, Raio.pilula)
                            .toggleable(value = on, role = Role.Checkbox) { itens = if (on) itens - id else itens + id }
                            .padding(horizontal = Espaco.e2),
                        contentAlignment = Alignment.Center,
                    ) { BasicText(nome, style = Tipos.corpo.copy(color = if (on) c.fundo else c.tinta2, fontWeight = FontWeight.SemiBold)) }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BasicText("Comentário (opcional)".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
            BasicTextField(
                value = comentario,
                // colar um texto longo corta no limite (em vez de ignorar a colagem)
                onValueChange = { comentario = it.take(COMENTARIO_MAXIMO) },
                textStyle = Tipos.corpo.copy(color = c.tinta),
                cursorBrush = SolidColor(c.tinta),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                minLines = 3,
                modifier = Modifier.fillMaxWidth().background(c.superficie, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(Espaco.e2)
                    .semantics { contentDescription = "Comentário" },
                decorationBox = { campo ->
                    Box {
                        if (comentario.isEmpty()) BasicText("Ex.: calibrador quebrado, fila grande à noite…", style = Tipos.corpo.copy(color = c.tinta3))
                        campo()
                    }
                },
            )
            Row {
                BasicText("Aparece com seu nome e foto", Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta2))
                BasicText("${comentario.length}/$COMENTARIO_MAXIMO", style = Tipos.numero.copy(fontSize = Escala.corpo, color = c.tinta2))
            }
        }

        erro?.let { Aviso(it) }
        when {
            enviando -> BotaoLinha("Publicando…", {}, Modifier.fillMaxWidth(), enabled = false)
            nota == 0 -> BotaoLinha("Escolha uma nota para publicar", {}, Modifier.fillMaxWidth(), enabled = false)
            else -> BotaoAcao("Publicar avaliação", ::publicar)
        }
        BasicText(
            "Só dá para avaliar estando no posto · uma vez a cada 30 dias",
            style = Tipos.corpo.copy(color = c.tinta2, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Todos os comentários do posto, com denúncia (3 pessoas e o comentário sai). */
@Composable
fun TelaComentarios(dep: Dependencias, postoId: Int, postoNome: String, voltar: () -> Unit) {
    val c = Corrida.cores
    val escopo = rememberCoroutineScope()
    var lista by remember { mutableStateOf<List<Avaliacao>?>(null) }
    var meuId by remember { mutableStateOf<String?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    var denunciados by remember { mutableStateOf(setOf<Int>()) }
    var confirmando by remember { mutableStateOf<Int?>(null) }
    var enviandoDenuncia by remember { mutableStateOf(false) }
    // erro da denúncia aparece junto do comentário, não no topo da lista
    var erroDenuncia by remember { mutableStateOf<Pair<Int, String>?>(null) }

    LaunchedEffect(postoId) {
        try {
            lista = dep.api.avaliacoes(postoId, 50)
            meuId = runCatching { dep.conta.meuId() }.getOrNull()
        } catch (e: Exception) {
            erro = mensagemDeErro(e)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        BotaoIcone(Icones.voltar, "Voltar ao posto", voltar)
        val l = lista
        Moldura("Avaliações · $postoNome", "O que dizem", when { l != null -> "${app.corridacerta.util.plural(l.size, "avaliação", "avaliações")} de quem esteve aqui"; erro != null -> "Não deu para carregar"; else -> "Carregando…" })
        erro?.let { Aviso(it, cor = c.erro) }
        if (l != null) {
            Column {
                for (a in l) {
                    CartaoAvaliacao(dep, a) {
                        erroDenuncia?.takeIf { it.first == a.id }?.let { Aviso(it.second, cor = c.erro) }
                        when {
                            a.author.id == meuId -> BasicText("Sua avaliação".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
                            a.id in denunciados -> BasicText("Denúncia enviada".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3))
                            confirmando == a.id -> Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e2), verticalAlignment = Alignment.CenterVertically) {
                                BasicText("Denunciar este comentário?", Modifier.weight(1f), style = Tipos.corpo.copy(color = c.tinta))
                                LinkPequeno("Sim") {
                                    // um toque só: o segundo enquanto envia não manda outra denúncia
                                    if (enviandoDenuncia) return@LinkPequeno
                                    enviandoDenuncia = true
                                    escopo.launch {
                                        erroDenuncia = try {
                                            dep.api.denunciar(dep.conta.garantirToken(), a.id); denunciados = denunciados + a.id; null
                                        } catch (e: Exception) { a.id to mensagemDeErro(e) }
                                        confirmando = null
                                        enviandoDenuncia = false
                                    }
                                }
                                LinkPequeno("Não") { confirmando = null }
                            }
                            a.comment != null -> Row(
                                Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClickLabel = "Denunciar comentário") { confirmando = a.id },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Espaco.meio),
                            ) {
                                Icone(Icones.bandeira, c.tinta2, tamanho = 16.dp)
                                BasicText("Denunciar", style = Tipos.corpo.copy(color = c.tinta2))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkPequeno(texto: String, aoTocar: () -> Unit) {
    Box(Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClick = aoTocar).padding(horizontal = Espaco.e1), contentAlignment = Alignment.Center) {
        BasicText(texto, style = Tipos.corpo.copy(color = Corrida.cores.info, fontWeight = FontWeight.SemiBold))
    }
}
