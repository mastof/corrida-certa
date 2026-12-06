package app.corridacerta.ui.telas.combustivel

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.DetalhePosto
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.EstadoVazio
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.Combustivel
import app.corridacerta.util.distancia
import app.corridacerta.util.nomeDaBandeira
import app.corridacerta.util.nomeDoPosto
import app.corridacerta.util.precoBomba
import app.corridacerta.dados.meuId
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Combustíveis do totem: os 4 principais sempre; diesel comum e GNV só se tiverem preço. */
private val SEMPRE = listOf(Combustivel.Gasolina, Combustivel.Etanol, Combustivel.Aditivada, Combustivel.DieselS10)

@Composable
fun TelaPosto(dep: Dependencias, id: Int, combustivel: Combustivel, ir: (Rota) -> Unit, voltar: () -> Unit) {
    val c = Corrida.cores
    val contexto = LocalContext.current
    val escopo = rememberCoroutineScope()
    var detalhe by remember { mutableStateOf<DetalhePosto?>(null) }
    var distanciaM by remember { mutableStateOf<Int?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    var tentativa by remember { mutableIntStateOf(0) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var enviando by remember { mutableStateOf(false) }
    var meuId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(id, tentativa) {
        erro = null
        try {
            meuId = runCatching { dep.conta.meuId() }.getOrNull()
            val d = dep.api.posto(id)
            detalhe = d
            val eu = dep.localizacao.atual()
            val lugar = d.station.location
            distanciaM = if (eu != null && lugar != null) distanciaEntre(eu.lat, eu.lng, lugar.lat, lugar.lng) else null
        } catch (e: Exception) {
            erro = mensagemDeErro(e)
        }
    }

    fun contribuir(acao: suspend (token: String, onde: app.corridacerta.dados.Ponto) -> app.corridacerta.dados.ResultadoContribuicao, ok: String) {
        if (enviando) return
        escopo.launch {
            enviando = true
            // sem localização: avisa direto (o cancelamento da corrotina também é IllegalStateException)
            aviso = try {
                val onde = dep.localizacao.atual()
                if (onde == null) "Não deu para saber onde você está. Ligue a localização e tente de novo."
                else {
                    val r = acao(dep.conta.garantirToken(), onde)
                    if (r.contribution.status == "confirmed") "Confirmado. Obrigado!" else ok
                }
            } catch (e: Exception) {
                mensagemDeErro(e)
            }
            enviando = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e2),
    ) {
        BotaoIcone(Icones.voltar, "Voltar para os postos", voltar, Modifier.padding(start = 0.dp))

        val d = detalhe
        if (d == null) {
            if (erro != null) {
                EstadoVazio(Icones.semSinal, "Não deu para abrir o posto", erro!!) { BotaoLinha("Tentar de novo", { tentativa++ }, Modifier.fillMaxWidth()) }
            } else {
                Moldura("Posto", "Carregando", "Buscando os preços deste posto…")
            }
            return@Column
        }

        val s = d.station
        val nome = nomeDoPosto(s.name)
        Moldura(
            sobrelinha = distanciaM?.let { "Posto · ${distancia(it)} de você" } ?: "Posto",
            titulo = nome,
            subtitulo = listOfNotNull(nomeDaBandeira(s.brand), s.address?.let(::enderecoCurto)).joinToString(" · ").ifEmpty { "Endereço não informado" },
        )

        // Totem: a placa de preços do posto (DESIGN.md 6.8)
        Column(Modifier.fillMaxWidth().border(1.dp, c.linhaForte, Raio.card).background(c.superficie, Raio.card)) {
            Row(
                Modifier.fillMaxWidth().background(c.tinta, Raio.card.copy(bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp), bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp)))
                    .padding(horizontal = Espaco.e2, vertical = Espaco.e1),
            ) {
                BasicText((if (d.prices[Combustivel.Gnv.codigo] != null) "Preço por litro · GNV por m³" else "Preço por litro").uppercase(), Modifier.weight(1f), style = Tipos.rotulo.copy(color = c.fundo))
                BasicText("R$", style = Tipos.rotulo.copy(color = c.fundo))
            }
            val lista = SEMPRE + listOf(Combustivel.Diesel, Combustivel.Gnv).filter { d.prices[it.codigo] != null }
            lista.forEachIndexed { i, comb ->
                val preco = d.prices[comb.codigo]
                val pendente = d.pendingReports.firstOrNull { it.fuel == comb.codigo }
                Row(
                    Modifier.fillMaxWidth().padding(Espaco.e2),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Espaco.e2),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                        BasicText(comb.longo, style = Tipos.display.copy(fontSize = Escala.t1, letterSpacing = Tipos.corpo.letterSpacing, color = if (preco != null) c.tinta else c.tinta2), modifier = Modifier.semantics { heading() })
                        if (preco != null) LinhaFonte(preco) else BasicText("Sem preço recente", style = Tipos.rotulo.copy(color = c.tinta2, letterSpacing = Tipos.corpo.letterSpacing))
                        preco?.author?.let { a -> PorQuem(dep, a, if (a.id == meuId) "por você" else null) }
                        if (pendente != null && pendente.author?.id == meuId) {
                            // o próprio reporte: não dá para conferir, só esperar
                            val faltam = kotlin.math.ceil(pendente.requiredScore - pendente.score).toInt().coerceAtLeast(1)
                            Row(Modifier.heightIn(min = Espaco.alvo), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                                Icone(Icones.relogio, c.alerta, tamanho = 16.dp)
                                BasicText(
                                    "Seu preço ${precoBomba((pendente.price * 1000).roundToInt())} · falta${if (faltam == 1) "" else "m"} $faltam confirmaç${if (faltam == 1) "ão" else "ões"}",
                                    style = Tipos.rotulo.copy(color = c.alerta, letterSpacing = Tipos.corpo.letterSpacing, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        } else if (pendente != null) {
                            Row(
                                Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button) {
                                    ir(Rota.Confere(Conferir(pendente.contributionId, s.id, nome, pendente.fuel, pendente.price, pendente.createdAt, pendente.score, pendente.requiredScore, pendente.author)))
                                },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Espaco.meio),
                            ) {
                                Icone(Icones.relogio, c.alerta, tamanho = 16.dp)
                                BasicText(
                                    "Novo: ${precoBomba((pendente.price * 1000).roundToInt())} por ${pendente.author?.name ?: "um motorista"} · conferir",
                                    style = Tipos.rotulo.copy(color = c.alerta, letterSpacing = Tipos.corpo.letterSpacing, fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                    if (preco != null) {
                        BasicText(precoBomba((preco.price * 1000).roundToInt()), style = Tipos.numero.copy(fontSize = Escala.t4, color = c.tinta))
                    } else {
                        Box(Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button) { ir(Rota.Informar(s.id, comb)) }, contentAlignment = Alignment.Center) {
                            BasicText("Informar", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
                if (i < lista.lastIndex) Box(Modifier.fillMaxWidth().padding(horizontal = 0.dp).heightIn(min = 1.dp, max = 1.dp).background(c.linha))
            }
        }

        CompensaDesviar(dep, d, distanciaM)

        aviso?.let { Aviso(it) }

        Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BotaoAcao("Ir até o posto", {
                val ok = s.location?.let { abrirNavegacao(contexto, it, nome) } ?: false
                if (!ok) aviso = "Nenhum app de mapas instalado para abrir a rota."
            }, Modifier.weight(2f))
            // abre no combustível escolhido no mapa
            BotaoLinha("Informar", { ir(Rota.Informar(s.id, combustivel)) }, Modifier.weight(1f))
        }

        SecaoAvaliacao(dep, d.rating, aoVerTodos = { ir(Rota.Comentarios(s.id, nome)) }, aoAvaliar = { ir(Rota.Avaliar(s.id, nome)) })

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            LinkFantasma("Pino no lugar errado?") {
                contribuir({ t, onde -> dep.api.corrigirPino(t, s.id, onde) }, "Recebido: o pino vai para onde você está quando outros motoristas confirmarem.")
            }
            LinkFantasma("Posto fechou?") {
                contribuir({ t, onde -> dep.api.informarFechado(t, s.id, onde) }, "Recebido: o posto sai do mapa quando outros motoristas confirmarem.")
            }
        }
    }
}

@Composable
private fun LinkFantasma(texto: String, aoTocar: () -> Unit) {
    Box(Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClick = aoTocar).padding(horizontal = Espaco.e1), contentAlignment = Alignment.Center) {
        BasicText(texto, style = Tipos.corpo.copy(color = Corrida.cores.tinta2))
    }
}

/** "RUA DA CONSOLACAO, 500 - LOJA 1" → "Rua da Consolacao, 500". */
private fun enderecoCurto(endereco: String): String {
    val base = endereco.substringBefore(" - ").trim()
    return if (base.any { it.isLowerCase() }) base else nomeDoPosto(base)
}

/** Distância em metros (haversine), para "450 m de você". */
fun distanciaEntre(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Int {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2).let { it * it }
    return (2 * r * Math.asin(Math.min(1.0, Math.sqrt(h)))).roundToInt()
}

/** "foto · por Ana Lima": quem informou o preço da comunidade. */
@Composable
fun PorQuem(dep: Dependencias, a: app.corridacerta.dados.Autor, rotulo: String? = null) {
    val c = Corrida.cores
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        app.corridacerta.ui.componentes.Avatar(a.photoUrl, a.name, 20.dp, dep.api::baixarFoto)
        BasicText(
            rotulo ?: "por ${a.name ?: "um motorista"} · ${app.corridacerta.util.nivelPublico(a.level)}",
            style = Tipos.rotulo.copy(color = c.tinta2, letterSpacing = Tipos.corpo.letterSpacing, fontWeight = FontWeight.Normal),
        )
    }
}
