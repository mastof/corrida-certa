package app.corridacerta.ui.telas.combustivel

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.ContaRepositorio
import app.corridacerta.dados.CorridaApi
import app.corridacerta.dados.ErroApi
import app.corridacerta.dados.Localizacao
import app.corridacerta.dados.Ponto
import app.corridacerta.dados.Preco
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.Combustivel
import app.corridacerta.util.Fonte
import app.corridacerta.util.idade
import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

/** O que as telas de combustível precisam. */
class Dependencias(
    val api: CorridaApi,
    val conta: ContaRepositorio,
    val localizacao: Localizacao,
    /** Veículo do motorista: fica só no celular (M-B). */
    val veiculos: app.corridacerta.dados.GuardaVeiculo = app.corridacerta.dados.GuardaVeiculoNaMemoria(),
    /** Distância pela rua (OSRM); null = só linha reta. */
    val rotas: app.corridacerta.dados.Rotas? = null,
    /** Corridas lidas das notificações, esperando a pessoa conferir. */
    val detectadas: app.corridacerta.dados.GuardaDetectadas = app.corridacerta.dados.GuardaDetectadasNaMemoria(),
    /** Busca de endereço (Nominatim) para a corrida particular; null = sem busca. */
    val geocodificador: app.corridacerta.dados.Geocodificador? = null,
    /** Turnos (início e fim de quando ficou online): só no celular. */
    val turnos: app.corridacerta.dados.GuardaTurnos = app.corridacerta.dados.GuardaTurnosNaMemoria(),
    /** Assinatura do Pro pela Google Play (null nos testes). */
    val assinatura: app.corridacerta.assinatura.Assinatura? = null,
)

/** Raio da busca (DESIGN/ESCOPO: postos num raio de 3 km). */
const val RAIO_BUSCA_M = 3000

/** Códigos do backend cuja mensagem é técnica (ou em inglês): nunca vão para a tela. */
private val CODIGOS_TECNICOS = setOf("bad_request", "invalid_request", "internal_error")
private val CODIGO_DO_APP = Regex("^[a-z0-9_]+$")

/**
 * Mensagem para a pessoa. Só aparece o texto que o backend escreveu para ela
 * (erro com código do app, em português); o resto vira frase pronta, nunca
 * texto cru de exceção.
 */
fun mensagemDeErro(e: Throwable): String = when (e) {
    // saiu da tela no meio do pedido: não é erro, segue o cancelamento
    is kotlinx.coroutines.CancellationException -> throw e
    is ErroApi if e.codigo == "too_far" && e.distanciaM != null ->
        "Você está a ${app.corridacerta.util.distancia(e.distanciaM)} do posto. Chegue a até 300 m para enviar."
    is ErroApi -> { if (e.status >= 500) app.corridacerta.erros.RelatorioErros.registrar(e)
        e.mensagem?.takeIf { textoDoApp(e) }
            ?: when {
                e.status >= 500 -> "O servidor está com problema. Tente de novo em instantes."
                e.status == 429 -> "Muitas tentativas seguidas. Espere um minuto e tente de novo."
                else -> "Não deu certo agora. Tente de novo."
            } }
    is IOException -> "Sem conexão com o servidor. Confira a internet e tente de novo."
    // erro que não era para acontecer: vira relatório automático (com print da tela do app)
    else -> { app.corridacerta.erros.RelatorioErros.registrar(e); "Algo deu errado. Tente de novo." }
}

/** A mensagem veio de um erro do app (AppError no backend), escrita para a pessoa. */
private fun textoDoApp(e: ErroApi): Boolean {
    val codigo = e.codigo ?: return false
    return !e.mensagem.isNullOrBlank() && codigo !in CODIGOS_TECNICOS && CODIGO_DO_APP.matches(codigo)
}

private val jsonEstado = Json { ignoreUnknownKeys = true }

/** Guarda um valor @Serializable como JSON no estado salvo (rotação, troca de aba). */
fun <T : Any> salvarComoJson(serializador: KSerializer<T>): Saver<T?, String> = Saver(
    save = { v -> v?.let { jsonEstado.encodeToString(serializador, it) } },
    restore = { runCatching { jsonEstado.decodeFromString(serializador, it) }.getOrNull() },
)

/** A pilha de telas da aba em texto, para sobreviver à rotação. */
fun pilhaEmTexto(pilha: List<Rota>): String = jsonEstado.encodeToString(ListSerializer(Rota.serializer()), pilha)

/** Pilha salva de volta; texto estragado ou vazio = só o mapa. */
fun pilhaDoTexto(texto: String): List<Rota> =
    runCatching { jsonEstado.decodeFromString(ListSerializer(Rota.serializer()), texto) }.getOrNull()
        ?.takeIf { it.isNotEmpty() } ?: listOf(Rota.Mapa)

/** Abre o app de mapas/navegação que a pessoa usa, já no posto. */
fun abrirNavegacao(contexto: Context, destino: Ponto, nome: String): Boolean = try {
    val uri = "geo:${destino.lat},${destino.lng}?q=${destino.lat},${destino.lng}(${Uri.encode(nome)})".toUri()
    contexto.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** Seletor de combustível em pílulas (rolagem horizontal). Ativo = tinta cheia. */
@Composable
fun SeletorCombustivel(
    opcoes: List<Combustivel>,
    atual: Combustivel,
    aoEscolher: (Combustivel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Corrida.cores
    // a fila sai da margem da tela e rola até a borda; a margem vira folga no começo e no fim
    Row(
        modifier
            .layout { medida, limites ->
                val extra = Espaco.e2.roundToPx() * 2
                val p = medida.measure(limites.copy(minWidth = limites.minWidth + extra, maxWidth = limites.maxWidth + extra))
                layout(p.width - extra, p.height) { p.place(-extra / 2, 0) }
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Espaco.e2),
        horizontalArrangement = Arrangement.spacedBy(Espaco.e1),
    ) {
        for (op in opcoes) {
            val ativo = op == atual
            Box(
                Modifier
                    .heightIn(min = Espaco.alvo)
                    .background(if (ativo) c.tinta else c.superficie, Raio.pilula)
                    .border(1.dp, if (ativo) c.tinta else c.linhaForte, Raio.pilula)
                    .selectable(selected = ativo, role = Role.RadioButton) { aoEscolher(op) }
                    .padding(horizontal = Espaco.e2),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    op.curto,
                    style = Tipos.corpo.copy(color = if (ativo) c.fundo else c.tinta2, fontWeight = if (ativo) FontWeight.SemiBold else FontWeight.Medium),
                )
            }
        }
    }
}

/** "✓ Motoristas · há 2 h" na cor e com o símbolo fixos da fonte (DESIGN.md, parte 2). */
@Composable
fun LinhaFonte(preco: Preco, modifier: Modifier = Modifier, extra: String? = null) {
    val c = Corrida.cores
    val fonte = Fonte.doCodigo(preco.source)
    val (icone, cor) = when (fonte) {
        Fonte.Motoristas -> Icones.ok to c.ok
        Fonte.Google -> Icones.globo to c.tinta2
        Fonte.Anp -> Icones.predio to c.tinta2
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        Icone(icone, cor, tamanho = 16.dp)
        BasicText(
            listOfNotNull(fonte.nome, idade(preco.observedAt), extra).joinToString(" · "),
            style = Tipos.rotulo.copy(color = cor, letterSpacing = Tipos.corpo.letterSpacing, fontWeight = if (fonte == Fonte.Motoristas) FontWeight.SemiBold else FontWeight.Normal),
        )
    }
}

/** Botão só de ícone com alvo de 44 dp e rótulo para leitor de tela. */
@Composable
fun BotaoIcone(icone: androidx.compose.ui.graphics.vector.ImageVector, descricao: String, aoTocar: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(Espaco.alvo)
            .clickable(role = Role.Button, onClick = aoTocar)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) { Icone(icone, Corrida.cores.tinta, tamanho = 24.dp) }
}

/** Aviso em caixa (erro ou alerta), uma frase. */
@Composable
fun Aviso(texto: String, modifier: Modifier = Modifier, cor: androidx.compose.ui.graphics.Color = Corrida.cores.alerta) {
    BasicText(
        texto,
        style = Tipos.corpo.copy(color = Corrida.cores.tinta),
        modifier = modifier
            .fillMaxWidth()
            .background(cor.copy(alpha = if (Corrida.cores.escuro) 0.16f else 0.10f), Raio.controle)
            .border(1.dp, cor.copy(alpha = 0.5f), Raio.controle)
            .padding(Espaco.e2),
    )
}
