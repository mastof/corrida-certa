package app.corridacerta.ui.telas.combustivel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.corridacerta.dados.Custo
import app.corridacerta.dados.DetalhePosto
import app.corridacerta.dados.Posto
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import app.corridacerta.util.Combustivel
import app.corridacerta.util.distancia
import app.corridacerta.util.nomeDoPosto
import app.corridacerta.util.precoBomba
import app.corridacerta.util.reais
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * "Compensa desviar?" (ESCOPO M-A, com o custo do M-B): compara este posto com
 * o posto com preço mais perto de você. Economia no abastecimento menos o custo
 * de rodar a mais (ida e volta, pela rua quando o OSRM responde) pelo custo
 * variável por km do seu veículo.
 * Mostra a conta, não só o veredito.
 */
@Composable
fun CompensaDesviar(dep: Dependencias, d: DetalhePosto, distanciaM: Int?) {
    val c = Corrida.cores
    val v = remember { dep.veiculos.ler() }
    if (v == null) {
        Nota("Compensa desviar até aqui? Cadastre seu veículo em Perfil › Configuração › Seu veículo e o app faz a conta.")
        return
    }
    val comb = Combustivel.doCodigo(v.combustivel) ?: return
    val aqui = d.prices[v.combustivel]?.price ?: return // sem preço do seu combustível aqui: nada a comparar
    val dAqui = distanciaM ?: return

    var perto by remember { mutableStateOf<List<Posto>?>(null) }
    var onde by remember { mutableStateOf<app.corridacerta.dados.Ponto?>(null) }
    LaunchedEffect(d.station.id, v.combustivel) {
        perto = runCatching {
            val eu = dep.localizacao.atual() ?: return@runCatching null
            onde = eu
            dep.api.perto(eu.lat, eu.lng, RAIO_BUSCA_M, v.combustivel, "distance")
        }.getOrNull()
    }
    val lista = perto ?: return

    val custoKm = Custo.calcular(v, Custo.mediana(lista.mapNotNull { it.prices[v.combustivel]?.price }))
    val ref = lista.filter { it.id != d.station.id && it.prices[v.combustivel] != null && it.distanceM != null }.minByOrNull { it.distanceM!! }

    // distância pela rua (OSRM); sem resposta, fica a linha reta
    var pelaRua by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(ref?.id, onde) {
        val eu = onde
        val aquiLugar = d.station.location
        val refLugar = ref?.location
        pelaRua = if (eu == null || aquiLugar == null || refLugar == null) null
        else dep.rotas?.pelaRua(eu, listOf(aquiLugar, refLugar))?.let { r ->
            val a = r.getOrNull(0)
            val b = r.getOrNull(1)
            if (a != null && b != null) a to b else null
        }
    }
    val distAqui = pelaRua?.first ?: dAqui.toDouble()
    val distRef = pelaRua?.second ?: ref?.distanceM?.toDouble()
    val medida = if (pelaRua != null) "pela rua" else "em linha reta"

    Column(
        Modifier.fillMaxWidth().border(1.dp, c.linhaForte, Raio.card).background(c.superficie, Raio.card).padding(Espaco.e2),
        verticalArrangement = Arrangement.spacedBy(Espaco.e1),
    ) {
        BasicText("Compensa desviar? · ${comb.curto}".uppercase(), style = Tipos.rotulo.copy(color = c.tinta3), modifier = Modifier.semantics { heading() })
        val variavel = custoKm.variavel
        when {
            ref == null -> BasicText("Nenhum outro posto com preço de ${comb.emFrase} por perto para comparar.", style = Tipos.corpo.copy(color = c.tinta2))
            variavel == null -> BasicText("Para fazer a conta, falta ${custoKm.faltando.joinToString(" e ")} do seu veículo (Perfil › Configuração › Seu veículo).", style = Tipos.corpo.copy(color = c.tinta2))
            distRef == null || distAqui <= distRef -> {
                Veredito(true, "Sem desvio")
                BasicText("É o posto com preço de ${comb.emFrase} mais perto de você.", style = Tipos.corpo.copy(color = c.tinta2))
            }
            else -> {
                val precoRef = ref.prices[v.combustivel]!!.price
                val kmAMais = 2.0 * (distAqui - distRef) / 1000
                val litros = v.litrosParaDesvio
                val r = Custo.desvio(aqui, precoRef, litros, kmAMais, variavel)
                Veredito(r.compensa, if (r.compensa) "Compensa" else "Não compensa")
                val unidade = if (comb == Combustivel.Gnv) "m³" else "L"
                Conta(
                    "Mais perto: ${nomeDoPosto(ref.name)}",
                    "${distancia(distRef.roundToInt())} $medida · ${precoBomba((precoRef * 1000).roundToInt())}",
                )
                Conta(
                    if (r.economia >= 0) "Economia no abastecimento" else "Aqui é mais caro",
                    "(${precoBomba((precoRef * 1000).roundToInt())} − ${precoBomba((aqui * 1000).roundToInt())}) × ${km(litros, 0)} $unidade",
                    reais(abs(r.economia)),
                )
                Conta(
                    "Desvio (ida e volta)",
                    "${km(kmAMais, 1)} km a mais × ${reais(variavel)}/km",
                    reais(r.custoDoDesvio),
                )
                Conta(
                    if (r.saldo >= 0) "Sobra no bolso" else "Você perde",
                    null,
                    reais(abs(r.saldo)),
                    forte = true,
                )
                BasicText("Distâncias $medida, de onde você está; abastecendo ${km(litros, 0)} $unidade.", style = Tipos.corpo.copy(color = c.tinta2))
            }
        }
    }
}

/** Semáforo de dois estados: cor + forma + palavra (DESIGN.md). */
@Composable
private fun Veredito(bom: Boolean, texto: String) {
    val c = Corrida.cores
    val cor = if (bom) c.ok else c.erro
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) {
        Icone(if (bom) Icones.ok else Icones.fechar, cor, tamanho = 28.dp)
        BasicText("$texto.", style = Tipos.display.copy(color = cor, fontSize = Escala.t3))
    }
}

@Composable
private fun Conta(rotulo: String, detalhe: String?, valor: String? = null, forte: Boolean = false) {
    val c = Corrida.cores
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
        Column(Modifier.weight(1f)) {
            BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta, fontWeight = if (forte) FontWeight.Bold else FontWeight.Normal))
            // leitura nunca abaixo de 16 (DESIGN parte 3)
            detalhe?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta2)) }
        }
        valor?.let { BasicText(it, style = Tipos.numero.copy(color = c.tinta, fontSize = if (forte) Escala.t2 else Escala.t1)) }
    }
}

@Composable
private fun Nota(texto: String) {
    BasicText(texto, style = Tipos.corpo.copy(color = Corrida.cores.tinta2))
}

private fun km(v: Double, casas: Int) =
    DecimalFormat(if (casas == 0) "0" else "0." + "0".repeat(casas), DecimalFormatSymbols(Locale.forLanguageTag("pt-BR"))).format(v)
