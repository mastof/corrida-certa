package app.corridacerta.dados

import java.io.InputStream
import java.text.Normalizer
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.zip.ZipInputStream

/*
 * Importar extrato: o arquivo que a plataforma entrega quando a pessoa pede os
 * próprios dados (direito da LGPD), uma planilha CSV qualquer, ou o texto lido
 * de um print da tela de ganhos. Cada plataforma muda o nome das colunas, então
 * a leitura procura as colunas pelo sentido (data, valor, distância, tempo,
 * situação) e não por um formato fixo. Nada é importado sem a prévia.
 */

/** Uma corrida achada no arquivo ou no print, antes de entrar no extrato. */
data class Achada(
    val em: Instant,
    val valor: Double,
    val km: Double? = null,
    val minutos: Int? = null,
    /**
     * Linha do arquivo (a partir de 1, sem o cabeçalho) quando a planilha só
     * tem a data, sem hora: todas ficam ao meio-dia, e só a linha as separa.
     */
    val linhaSemHora: Int? = null,
)

/** O que a leitura entendeu: corridas e quantas linhas foram deixadas de lado (canceladas, sem valor). */
data class Leitura(val corridas: List<Achada>, val ignoradas: Int = 0, val arquivo: String? = null)

/** Prévia antes de importar: novas (com e sem km) e as que já estavam no extrato. */
data class Previa(val comKm: List<Achada>, val semKm: List<Achada>, val repetidas: Int) {
    val novas: Int get() = comKm.size + semKm.size
    val todas: List<Achada> get() = (comKm + semKm).sortedByDescending { it.em }
}

object ImportarExtrato {
    private const val VALOR_MAXIMO = 2000.0
    private const val MILHA_KM = 1.609344

    /* ---------------- arquivo ---------------- */

    /** ZIP (pacote de dados) ou CSV. Do ZIP, usa a planilha com mais corridas. */
    fun lerArquivo(nome: String?, entrada: InputStream, fuso: ZoneId): Leitura {
        val bytes = entrada.readBytes()
        val ehZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!ehZip) return lerCsv(decodificar(bytes), fuso).copy(arquivo = nome)
        var melhor = Leitura(emptyList())
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val n = e.name.lowercase()
                if (!e.isDirectory && (n.endsWith(".csv") || n.endsWith(".txt"))) {
                    val l = lerCsv(decodificar(zip.readBytes()), fuso)
                    if (l.corridas.size > melhor.corridas.size) melhor = l.copy(arquivo = e.name.substringAfterLast('/'))
                }
            }
        }
        return melhor
    }

    private fun decodificar(b: ByteArray): String {
        val utf8 = String(b, Charsets.UTF_8)
        // planilha salva no Excel em português costuma vir em Latin-1
        return if (utf8.contains(Char(0xFFFD))) String(b, Charsets.ISO_8859_1) else utf8.removePrefix(Char(0xFEFF).toString())
    }

    private enum class Papel { Data, Hora, Inicio, Fim, Valor, Distancia, Tempo, Situacao }

    private val LUGAR = listOf("endereco", "address", "local de", "lat", "lng", "lon", "cidade", "city")

    private class Colunas(val papel: Map<Papel, Int>, val fatorKm: Double, val tempoEmSegundos: Boolean)

    fun lerCsv(texto: String, fuso: ZoneId): Leitura {
        val linhas = texto.lines().filter { it.isNotBlank() }
        if (linhas.size < 2) return Leitura(emptyList())
        val sep = listOf(';', ',', '\t').maxBy { s -> dividir(linhas[0], s).size }
        val cabecalho = dividir(linhas[0], sep).map { normalizar(it) }
        val col = acharColunas(cabecalho) ?: return Leitura(emptyList(), linhas.size - 1)
        val achadas = mutableListOf<Achada>()
        var ignoradas = 0
        for ((i, linha) in linhas.drop(1).withIndex()) {
            val v = dividir(linha, sep)
            val a = runCatching { lerLinha(v, col, fuso, i + 1) }.getOrNull()
            if (a == null) ignoradas++ else achadas += a
        }
        return Leitura(achadas, ignoradas)
    }

    private fun acharColunas(cab: List<String>): Colunas? {
        fun achar(vararg pistas: String, evitar: List<String> = emptyList()): Int? {
            for (p in pistas) {
                val i = cab.indexOfFirst { h -> p in h && evitar.none { it in h } }
                if (i >= 0) return i
            }
            return null
        }
        val m = mutableMapOf<Papel, Int>()
        achar("status", "situacao", "estado")?.let { m[Papel.Situacao] = it }
        achar("begin trip", "inicio da viagem", "hora de inicio", "data de inicio", "started", "start time", "pickup time", "horario de embarque", "inicio", "embarque", evitar = LUGAR)
            ?.let { m[Papel.Inicio] = it }
        achar("dropoff time", "end time", "hora de termino", "hora final", "fim da viagem", "termino", "chegada", evitar = LUGAR)?.let { m[Papel.Fim] = it }
        if (Papel.Inicio !in m) {
            achar("request time", "data e hora", "date time", "datetime", "timestamp")?.let { m[Papel.Inicio] = it }
        }
        if (Papel.Inicio !in m) {
            achar("data", "date", "dia", evitar = listOf("atualiz", "update", "media"))?.let { m[Papel.Data] = it }
            achar("hora", "time", "horario")?.let { m[Papel.Hora] = it }
        }
        // valor: o que a pessoa ganhou vale mais que a tarifa cobrada do passageiro
        achar(
            "seus ganhos", "ganhos", "ganho", "earnings", "you earned", "valor liquido", "liquido", "net",
            "valor da corrida", "valor", "fare amount", "fare", "tarifa", "total", "amount", "preco", "pagamento",
            evitar = listOf("moeda", "currency", "gorjeta", "tip", "taxa", "fee", "imposto", "tax", "promo"),
        )?.let { m[Papel.Valor] = it }
        val iDist = achar("distance", "distancia", "km", "milhas", "miles", evitar = listOf("embarque", "pickup"))
        iDist?.let { m[Papel.Distancia] = it }
        val iTempo = achar("duration", "duracao", "tempo", "minutos", "min", evitar = listOf("espera", "wait"))
        iTempo?.let { m[Papel.Tempo] = it }
        val temQuando = Papel.Inicio in m || Papel.Data in m
        if (!temQuando || Papel.Valor !in m) return null
        val hDist = iDist?.let { cab[it] } ?: ""
        val fator = when {
            "mile" in hDist || "milha" in hDist -> MILHA_KM
            Regex("""\(m\)|metros|meters""").containsMatchIn(hDist) -> 0.001
            else -> 1.0
        }
        val hTempo = iTempo?.let { cab[it] } ?: ""
        val segundos = Regex("""seg|sec|\(s\)""").containsMatchIn(hTempo)
        return Colunas(m, fator, segundos)
    }

    private val CANCELADA = listOf("cancel", "unfulfilled", "nao realizada", "recusad", "rejected", "failed", "falhou", "expired", "expirad")

    private fun lerLinha(v: List<String>, col: Colunas, fuso: ZoneId, numero: Int): Achada? {
        fun campo(p: Papel) = col.papel[p]?.let { v.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
        campo(Papel.Situacao)?.let { s -> val n = normalizar(s); if (CANCELADA.any { it in n }) return null }
        val textoData = campo(Papel.Inicio) ?: campo(Papel.Data)?.let { d -> listOfNotNull(d, campo(Papel.Hora)).joinToString(" ") } ?: return null
        val inicio = dataHora(textoData, fuso) ?: return null
        val semHora = !temHora(textoData)
        val valor = campo(Papel.Valor)?.let { numero(it) }?.takeIf { it > 0 && it <= VALOR_MAXIMO } ?: return null
        val km = campo(Papel.Distancia)?.let { numero(it) }?.times(col.fatorKm)?.takeIf { it in 0.1..1000.0 }
        val minutos = campo(Papel.Tempo)?.let { duracao(it, col.tempoEmSegundos) }
            ?: campo(Papel.Fim)?.let { dataHora(it, fuso) }?.let { fim -> Duration.between(inicio, fim).toMinutes().toInt() }
        return Achada(inicio, arredondar(valor), km?.let { arredondar(it) }, minutos?.takeIf { it in 1..600 }, linhaSemHora = numero.takeIf { semHora })
    }

    /** Divide uma linha de CSV respeitando aspas. */
    internal fun dividir(linha: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        val atual = StringBuilder()
        var aspas = false
        var i = 0
        while (i < linha.length) {
            val ch = linha[i]
            when {
                ch == '"' && aspas && i + 1 < linha.length && linha[i + 1] == '"' -> { atual.append('"'); i++ }
                ch == '"' -> aspas = !aspas
                ch == sep && !aspas -> { out += atual.toString(); atual.clear() }
                else -> atual.append(ch)
            }
            i++
        }
        out += atual.toString()
        return out
    }

    internal fun normalizar(s: String): String =
        Normalizer.normalize(s.trim().trim('"').lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('_', ' ')

    /** "R$ 1.234,56", "46.70", "1,234.56", "12,1 km" → número. */
    internal fun numero(s: String): Double? {
        val t = s.replace(Regex("""[^\d.,\-]"""), "")
        if (t.isEmpty() || t == "-") return null
        val ponto = t.lastIndexOf('.')
        val virgula = t.lastIndexOf(',')
        val limpo = when {
            ponto >= 0 && virgula >= 0 -> if (virgula > ponto) t.replace(".", "").replace(',', '.') else t.replace(",", "")
            virgula >= 0 -> if (t.count { it == ',' } > 1) t.replace(",", "") else t.replace(',', '.')
            t.count { it == '.' } > 1 -> t.replace(".", "")
            else -> t
        }
        return limpo.toDoubleOrNull()
    }

    /** "15", "15 min", "00:15:30", "1h 05min", "930" (segundos) → minutos. */
    internal fun duracao(s: String, emSegundos: Boolean = false): Int? {
        val t = s.trim().lowercase()
        Regex("""^(\d{1,2}):(\d{2})(?::(\d{2}))?$""").find(t)?.let { m ->
            val (a, b) = m.destructured
            val c = m.groupValues[3]
            return if (c.isNotEmpty()) a.toInt() * 60 + b.toInt() + (if (c.toInt() >= 30) 1 else 0) else a.toInt() * 60 + b.toInt()
        }
        val h = Regex("""(\d+)\s*h""").find(t)?.groupValues?.get(1)?.toInt()
        val min = Regex("""(\d+)\s*min""").find(t)?.groupValues?.get(1)?.toInt()
        if (h != null || min != null) return (h ?: 0) * 60 + (min ?: 0)
        val n = numero(t) ?: return null
        return (if (emSegundos) n / 60.0 else n).let { Math.round(it).toInt() }
    }

    /** "PM", "p.m.", "AM" depois da hora (planilha em inglês). */
    private const val AM_PM = """(?:\s*([AaPp])\.?\s?[Mm]\.?(?![A-Za-z]))?"""
    private val ISO = Regex("""(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{1,2}):(\d{2})(?::(\d{2}))?(?:\.\d+)?$AM_PM)?\s*(Z|UTC|[+-]\d{2}:?\d{2})?""")
    private val BR = Regex("""(\d{1,2})/(\d{1,2})/(\d{2,4})(?:,?\s+(\d{1,2}):(\d{2})(?::(\d{2}))?$AM_PM)?""")

    /** 12 h → 24 h: "12 AM" é meia-noite, "12 PM" é meio-dia. */
    private fun hora24(h: Int, amPm: String): Int = when (amPm.lowercase()) {
        "p" -> if (h == 12) 12 else h + 12
        "a" -> if (h == 12) 0 else h
        else -> h
    }

    /** Datas e horas nos formatos que as plataformas e as planilhas usam. Sem fuso no texto, vale o do celular. */
    internal fun dataHora(s: String, fuso: ZoneId): Instant? {
        val t = s.trim().trim('"')
        ISO.find(t)?.let { m ->
            val g = m.groupValues
            val h = g[4].ifEmpty { "12" }.toInt().let { hora24(it, g[7]) }
            val dt = LocalDateTime.of(g[1].toInt(), g[2].toInt(), g[3].toInt(), h, g[5].ifEmpty { "0" }.toInt(), g[6].ifEmpty { "0" }.toInt())
            // "+0000 UTC" (pacote da Uber): o deslocamento vem antes do "UTC"
            val off = g[8]
            return when {
                off.startsWith("+") || off.startsWith("-") ->
                    dt.toInstant(ZoneOffset.of(if (off.length == 5) off.substring(0, 3) + ":" + off.substring(3) else off))
                off == "Z" || off == "UTC" || t.endsWith("UTC") -> dt.toInstant(ZoneOffset.UTC)
                else -> dt.atZone(fuso).toInstant()
            }
        }
        BR.find(t)?.let { m ->
            val g = m.groupValues
            val ano = g[3].toInt().let { if (it < 100) 2000 + it else it }
            val a = g[1].toInt()
            val b = g[2].toInt()
            // com AM/PM a planilha é americana (mês/dia); sem, dia/mês. Se não existir, tenta a outra ordem ("12/25/2026").
            val ordens = if (g[7].isNotEmpty()) listOf(a to b, b to a) else listOf(b to a, a to b)
            val d = ordens.firstNotNullOfOrNull { (mes, dia) -> runCatching { LocalDate.of(ano, mes, dia) }.getOrNull() } ?: return null
            val h = if (g[4].isEmpty()) LocalTime.NOON else LocalTime.of(hora24(g[4].toInt(), g[7]), g[5].toInt(), g[6].ifEmpty { "0" }.toInt())
            return d.atTime(h).atZone(fuso).toInstant()
        }
        return null
    }

    /** O texto da data traz a hora? (sem hora, a corrida fica ao meio-dia) */
    internal fun temHora(s: String): Boolean {
        val t = s.trim().trim('"')
        ISO.find(t)?.let { return it.groupValues[4].isNotEmpty() }
        BR.find(t)?.let { return it.groupValues[4].isNotEmpty() }
        return false
    }

    /* ---------------- print da tela de ganhos ---------------- */

    private val HORA = Regex("""\b([01]?\d|2[0-3])[:h]([0-5]\d)\b""")
    private val DINHEIRO = Regex("""R\$\s?(\d{1,3}(?:\.\d{3})*|\d+)[,.](\d{2})""")
    private val KM = Regex("""(\d+(?:[.,]\d+)?)\s?km\b""", RegexOption.IGNORE_CASE)
    private val MIN = Regex("""(\d{1,3})\s?min""", RegexOption.IGNORE_CASE)
    private val DIA_BARRA = Regex("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b""")
    private val DIA_EXTENSO = Regex("""\b(\d{1,2})\s+de\s+([a-zç]{3,})""", RegexOption.IGNORE_CASE)
    private val MESES = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")
    /** Linhas de soma, saldo ou bônus não são corrida. */
    private val NAO_E_CORRIDA = listOf("total", "saldo", "semana", "ganhos de", "resumo", "gorjeta", "promo", "bonus", "bônus", "taxa", "ajuste", "repasse", "saque", "transfer", "meta", "incentivo", "online", "média", "media")

    /**
     * Lê o texto de um print, linha por linha (de cima para baixo). Cada linha
     * com hora e valor em reais é uma corrida; km e minutos vêm da mesma linha
     * ou das duas seguintes. Datas ("04/12", "4 de dez") mudam o dia das linhas
     * de baixo; sem data, vale `dia`.
     */
    fun lerPrint(linhas: List<String>, dia: LocalDate, fuso: ZoneId): Leitura {
        var diaAtual = dia
        val achadas = mutableListOf<Achada>()
        var ignoradas = 0
        var i = 0
        while (i < linhas.size) {
            val l = linhas[i].replace(Char(0xA0), ' ')
            achaDia(l, dia)?.let { diaAtual = it }
            val hora = HORA.find(l)
            if (hora == null) { i++; continue }
            val janela = (i until minOf(i + 3, linhas.size)).map { linhas[it] }
            // a próxima hora (ou uma data) começa outra corrida: não pega o valor dela
            val ate = janela.drop(1).indexOfFirst { HORA.containsMatchIn(it) || achaDia(it, dia) != null }.let { if (it < 0) janela.size else it + 1 }
            val bloco = janela.take(ate).joinToString(" ")
            val dinheiro = DINHEIRO.find(bloco)
            if (dinheiro == null) { i++; continue }
            // só a linha da hora e a do valor dizem se é soma ou bônus
            val linhaDoValor = janela.take(ate).first { DINHEIRO.containsMatchIn(it) }
            val minusculo = (l + " " + linhaDoValor).lowercase()
            if (NAO_E_CORRIDA.any { it in minusculo }) { ignoradas++; i++; continue }
            val valor = (dinheiro.groupValues[1].replace(".", "") + "." + dinheiro.groupValues[2]).toDouble()
            if (valor <= 0 || valor > VALOR_MAXIMO) { ignoradas++; i++; continue }
            val (h, m) = hora.destructured
            val em = diaAtual.atTime(h.toInt(), m.toInt()).atZone(fuso).toInstant()
            val km = KM.find(bloco)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in 0.1..1000.0 }
            val minutos = MIN.findAll(bloco).map { it.groupValues[1].toInt() }.firstOrNull { it in 1..600 }
            achadas += Achada(em, valor, km, minutos)
            i += ate
        }
        return Leitura(achadas, ignoradas)
    }

    private fun achaDia(l: String, base: LocalDate): LocalDate? {
        DIA_BARRA.find(l)?.let { m ->
            val (d, mes) = m.destructured
            val ano = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { if (it < 100) 2000 + it else it }
            return dataPlausivel(d.toInt(), mes.toInt(), ano, base)
        }
        DIA_EXTENSO.find(l)?.let { m ->
            val mes = MESES.indexOfFirst { m.groupValues[2].lowercase().startsWith(it) }
            if (mes >= 0) return dataPlausivel(m.groupValues[1].toInt(), mes + 1, null, base)
        }
        return null
    }

    /** Sem ano, a data é a mais recente que não passa de hoje (print de dezembro lido em janeiro). */
    private fun dataPlausivel(d: Int, m: Int, ano: Int?, base: LocalDate): LocalDate? {
        if (ano != null) return runCatching { LocalDate.of(ano, m, d) }.getOrNull()
        val esteAno = runCatching { LocalDate.of(base.year, m, d) }.getOrNull() ?: return null
        return if (esteAno.isAfter(base)) esteAno.minusYears(1) else esteAno
    }

    /* ---------------- prévia e importação ---------------- */

    /**
     * Separa o que é novo do que já está no extrato. Mesma plataforma, valor
     * igual e até 5 min de diferença é a mesma corrida (o extrato pode ter vindo
     * à mão, pela tela ou pelos avisos); cada corrida do extrato casa com uma
     * só do arquivo. Repetidas dentro do próprio arquivo também saem, menos as
     * de planilha só com a data: todas ficam ao meio-dia, e duas entregas de
     * valor fixo no mesmo dia são duas corridas.
     */
    fun previa(lidas: List<Achada>, plataforma: String, existentes: List<Corrida>): Previa {
        val livres = existentes.filter { it.platform.equals(plataforma, ignoreCase = true) }
            .mapNotNull { c -> runCatching { Instant.parse(c.startedAt) }.getOrNull()?.let { it to c.amount } }
            .toMutableList()
        val vistas = mutableListOf<Achada>()
        val comHora = mutableListOf<Achada>() // as do arquivo já olhadas (novas ou não), para achar a linha repetida
        var repetidas = 0
        for (a in lidas.sortedWith(compareBy({ it.em }, { it.linhaSemHora }))) {
            val jaNoArquivo = a.linhaSemHora == null &&
                comHora.any { kotlin.math.abs(it.valor - a.valor) < 0.005 && Duration.between(it.em, a.em).abs() <= Duration.ofMinutes(5) }
            if (a.linhaSemHora == null) comHora += a
            if (jaNoArquivo) { repetidas++; continue }
            val i = livres.indexOfFirst { (em, valor) -> kotlin.math.abs(valor - a.valor) < 0.005 && Duration.between(em, a.em).abs() <= Duration.ofMinutes(5) }
            if (i >= 0) { livres.removeAt(i); repetidas++ } else vistas += a
        }
        return Previa(vistas.filter { it.km != null }, vistas.filter { it.km == null }, repetidas)
    }

    /** Id estável: importar o mesmo arquivo duas vezes atualiza em vez de duplicar (sem hora, a linha entra na conta). */
    fun id(plataforma: String, a: Achada): String {
        val chave = "${plataforma.lowercase()}|${a.em.epochSecond / 60}|${Math.round(a.valor * 100)}" + (a.linhaSemHora?.let { "|linha $it" } ?: "")
        // UUID derivado da corrida (o servidor só aceita UUID)
        return java.util.UUID.nameUUIDFromBytes("importada|$chave".toByteArray()).toString()
    }

    fun comoCorrida(plataforma: String, a: Achada): Corrida =
        Corrida(id(plataforma, a), a.em.toString(), plataforma, a.valor, a.km ?: 0.0, 0.0, a.minutos, origin = "importada")

    /** Sem km, vai para "a conferir" (Completar km), como as corridas lidas dos avisos. */
    fun comoDetectada(plataforma: String, a: Achada, origemDoTexto: String): Detectada =
        Detectada(id(plataforma, a), "importar", plataforma, a.em.toString(), a.valor, null, a.minutos, origemDoTexto, origem = "importada")

    private fun arredondar(v: Double) = Math.round(v * 100) / 100.0
}
