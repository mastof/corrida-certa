package app.corridacerta.ui.telas.ganhos

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import app.corridacerta.R
import app.corridacerta.dados.Extrato
import app.corridacerta.dados.RelatorioMes
import app.corridacerta.util.plural
import app.corridacerta.util.reais
import java.io.OutputStream
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * O PDF do mês, para imprimir ou mandar para o contador: papel branco, tinta
 * preta e a faixa amarela do app. A4 (595 × 842 pt), várias páginas se
 * precisar, com o cabeçalho das tabelas repetido em cada página.
 */
object PdfMes {
    private const val L = 595f
    private const val A = 842f
    private const val M = 44f
    private val TINTA = 0xFF14130F.toInt()
    private val TINTA2 = 0xFF5B5850.toInt()
    private val LINHA = 0xFFD8D4C8.toInt()
    private val FAIXA = 0xFFF2C230.toInt()
    private val FUNDO_CINZA = 0xFFF3F1EA.toInt()
    private val ptBR = Locale.forLanguageTag("pt-BR")

    fun escrever(contexto: Context, r: RelatorioMes, fuso: ZoneId, saida: OutputStream) {
        val doc = PdfDocument()
        val f = Fontes(contexto)
        val p = Paginas(doc, f)
        try {
            cabecalho(p, r)
            numeros(p, r)
            r.meta?.let { meta(p, it) }
            if (r.custoKm == null) p.nota("Sem o custo do veículo configurado: os valores mostram o que foi recebido, sem descontar o carro.")

            if (r.plataformas.isNotEmpty()) {
                p.secao("Por plataforma")
                val t = Tabela(listOf("Plataforma" to 0.40f, "Corridas" to 0.16f, "Recebido" to 0.22f, "Sobrou" to 0.22f))
                p.tabela(t, r.plataformas.map { listOf(it.plataforma, "${it.quantidade}", reais(it.recebido), reais(it.sobra)) })
            }
            if (r.dias.isNotEmpty()) {
                p.secao("Dia a dia")
                val dia = DateTimeFormatter.ofPattern("EEE dd/MM", ptBR)
                val t = Tabela(listOf("Dia" to 0.22f, "Corridas" to 0.13f, "Km" to 0.13f, "Recebido" to 0.18f, "Custo" to 0.16f, "Sobrou" to 0.18f))
                p.tabela(t, r.dias.map { listOf(dia.format(it.dia).replace(".", ""), "${it.corridas}", km(it.km), reais(it.recebido), reais(it.custo), reais(it.sobra)) })
            }
            if (r.corridas.isNotEmpty()) {
                p.secao("Todas as corridas")
                val quando = DateTimeFormatter.ofPattern("dd/MM HH:mm", ptBR).withZone(fuso)
                val custo = r.custoKm ?: 0.0
                val t = Tabela(listOf("Quando" to 0.20f, "Plataforma" to 0.24f, "Km" to 0.12f, "Min" to 0.09f, "Recebido" to 0.17f, "Sobrou" to 0.18f))
                p.tabela(t, r.corridas.map { c ->
                    listOf(
                        runCatching { quando.format(Instant.parse(c.startedAt)) }.getOrDefault(""), c.platform, km(c.kmTotal),
                        c.minutes?.toString() ?: "—", reais(c.amount), reais(Extrato.sobra(c, custo)),
                    )
                })
            } else {
                p.nota("Nenhuma corrida registrada neste mês.")
            }
            p.fechar()
            doc.writeTo(saida)
        } finally {
            doc.close()
        }
    }

    /* ---------------- blocos ---------------- */

    private fun cabecalho(p: Paginas, r: RelatorioMes) {
        val c = p.canvas
        // faixa de tinta de estrada + sobrelinha
        c.drawRect(M, p.y + 4f, M + 28f, p.y + 8f, preenchido(FAIXA))
        c.drawText("CORRIDA CERTA · RELATÓRIO DO MÊS", M + 38f, p.y + 10f, p.f.rotulo(9f, TINTA2))
        p.y += 40f
        val titulo = p.f.display(26f, TINTA)
        c.drawText(r.titulo, M, p.y, titulo)
        c.drawText(".", M + titulo.measureText(r.titulo), p.y, p.f.display(26f, FAIXA))
        p.y += 18f
        c.drawText("Gerado em ${r.geradoEm} pelo app Corrida Certa", M, p.y, p.f.corpo(9f, TINTA2))
        p.y += 30f

        val rotulo = if (r.custoKm != null) "LUCRO LÍQUIDO" else "RECEBIDO"
        c.drawText(rotulo, M, p.y, p.f.rotulo(9f, TINTA2))
        p.y += 40f
        c.drawText(reais(if (r.custoKm != null) r.resumo.sobra else r.resumo.recebido), M, p.y, p.f.display(40f, TINTA))
        p.y += 20f
        if (r.custoKm != null) {
            c.drawText(
                "${reais(r.resumo.recebido)} recebidos − ${reais(r.resumo.custo)} de custo do veículo (${reais(r.custoKm)} por km)",
                M, p.y, p.f.corpo(10f, TINTA2),
            )
            p.y += 14f
        }
        p.y += 16f
    }

    private fun numeros(p: Paginas, r: RelatorioMes) {
        val c = p.canvas
        val celulas = listOf(
            "CORRIDAS" to "${r.resumo.quantidade}",
            "KM RODADOS" to km(r.resumo.kmTotal),
            "HORAS ONLINE" to if (r.minutosOnline > 0) horasPdf(r.minutosOnline) else "—",
            "POR HORA ONLINE" to (r.sobraPorHoraOnline?.let { reais(it) } ?: "—"),
        )
        val alto = 58f
        val largura = (L - 2 * M) / celulas.size
        c.drawRoundRect(RectF(M, p.y, L - M, p.y + alto), 6f, 6f, contorno(LINHA))
        celulas.forEachIndexed { i, (rot, valor) ->
            val x = M + i * largura
            if (i > 0) c.drawLine(x, p.y, x, p.y + alto, contorno(LINHA))
            c.drawText(rot, x + 12f, p.y + 18f, p.f.rotulo(8f, TINTA2))
            c.drawText(valor, x + 12f, p.y + 44f, p.f.numero(18f, TINTA))
        }
        p.y += alto + 24f
    }

    private fun meta(p: Paginas, m: app.corridacerta.dados.SituacaoMeta) {
        val c = p.canvas
        c.drawText("META DO MÊS · ${reais(m.alvo)}", M, p.y, p.f.rotulo(9f, TINTA2))
        p.y += 22f
        c.drawText(if (m.batida) "Meta batida." else "Faltaram ${reais(m.falta)}.", M, p.y, p.f.display(16f, TINTA))
        p.y += 12f
        val barra = RectF(M, p.y, L - M, p.y + 8f)
        c.drawRoundRect(barra, 4f, 4f, preenchido(FUNDO_CINZA))
        c.drawRoundRect(RectF(M, p.y, M + (L - 2 * M) * m.fracao.toFloat().coerceAtLeast(0.02f), p.y + 8f), 4f, 4f, preenchido(FAIXA))
        p.y += 22f
        c.drawText("Sobrou ${reais(m.feito)} · ${(m.fracao * 100).toInt()}% da meta", M, p.y, p.f.corpo(9f, TINTA2))
        p.y += 24f
    }

    /* ---------------- páginas e tabelas ---------------- */

    private class Tabela(val colunas: List<Pair<String, Float>>) {
        private val deTexto = setOf("Plataforma", "Quando", "Dia")
        fun texto(i: Int) = colunas[i].first in deTexto
    }

    private class Paginas(val doc: PdfDocument, val f: Fontes) {
        var numero = 0
        lateinit var pagina: PdfDocument.Page
        val canvas: Canvas get() = pagina.canvas
        var y = 0f

        init { nova() }

        fun nova() {
            if (numero > 0) fecharPagina()
            numero++
            pagina = doc.startPage(PdfDocument.PageInfo.Builder(L.toInt(), A.toInt(), numero).create())
            y = M
        }

        private fun fecharPagina() {
            canvas.drawText("Corrida Certa · app de código aberto · página $numero", M, A - 24f, f.corpo(8f, TINTA2))
            doc.finishPage(pagina)
        }

        fun fechar() = fecharPagina()

        /** Garante espaço; se não couber, vira a página. Devolve true se virou. */
        fun caber(altura: Float): Boolean {
            if (y + altura <= A - 52f) return false
            nova()
            return true
        }

        fun secao(titulo: String) {
            caber(60f)
            canvas.drawText(titulo.uppercase(ptBR), M, y, f.rotulo(10f, TINTA))
            y += 6f
            canvas.drawLine(M, y, L - M, y, contorno(TINTA, 1.2f))
            y += 4f
        }

        fun nota(texto: String) {
            caber(24f)
            canvas.drawText(texto, M, y + 12f, f.corpo(9f, TINTA2))
            y += 24f
        }

        fun tabela(t: Tabela, linhas: List<List<String>>) {
            val largura = L - 2 * M
            val altoLinha = 18f
            fun cabecalhoDaTabela() {
                var x = M
                t.colunas.forEachIndexed { i, (nome, frac) ->
                    val w = largura * frac
                    texto(nome.uppercase(ptBR), x, w, y + 13f, f.rotulo(7.5f, TINTA2), direita = !t.texto(i))
                    x += w
                }
                y += altoLinha
                canvas.drawLine(M, y, L - M, y, contorno(LINHA))
            }
            cabecalhoDaTabela()
            linhas.forEachIndexed { n, linha ->
                if (caber(altoLinha)) cabecalhoDaTabela()
                if (n % 2 == 1) canvas.drawRect(M, y, L - M, y + altoLinha, preenchido(FUNDO_CINZA))
                var x = M
                linha.forEachIndexed { i, valor ->
                    val w = largura * t.colunas[i].second
                    texto(valor, x, w, y + 12.5f, if (t.texto(i)) f.corpo(9f, TINTA) else f.numero(9.5f, TINTA), direita = !t.texto(i))
                    x += w
                }
                y += altoLinha
            }
            y += 22f
        }

        /** Texto numa coluna: corta com "…" se não couber; números alinhados à direita. */
        private fun texto(s: String, x: Float, w: Float, base: Float, tinta: Paint, direita: Boolean) {
            val folga = 6f
            var t = s
            while (t.length > 1 && tinta.measureText(t) > w - 2 * folga) t = t.dropLast(2) + "…"
            val px = if (direita) x + w - folga - tinta.measureText(t) else x + folga
            canvas.drawText(t, px, base, tinta)
        }
    }

    /** Archivo (títulos e números) e Public Sans (texto), as mesmas fontes do app. */
    private class Fontes(contexto: Context) {
        private val archivo = runCatching { ResourcesCompat.getFont(contexto, R.font.archivo) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        private val publicSans = runCatching { ResourcesCompat.getFont(contexto, R.font.public_sans) }.getOrNull() ?: Typeface.DEFAULT
        private fun peso(base: Typeface, w: Int): Typeface =
            if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, w, false) else Typeface.create(base, if (w >= 600) Typeface.BOLD else Typeface.NORMAL)

        private fun tinta(tf: Typeface, w: Int, tam: Float, cor: Int, espacamento: Float = 0f) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = peso(tf, w); textSize = tam; color = cor; letterSpacing = espacamento
                fontVariationSettings = "'wght' $w"
            }

        fun display(tam: Float, cor: Int) = tinta(archivo, 800, tam, cor, -0.01f)
        fun numero(tam: Float, cor: Int) = tinta(publicSans, 700, tam, cor)
        fun corpo(tam: Float, cor: Int) = tinta(publicSans, 400, tam, cor)
        fun rotulo(tam: Float, cor: Int) = tinta(publicSans, 600, tam, cor, 0.08f)
    }

    private fun preenchido(cor: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cor; style = Paint.Style.FILL }
    private fun contorno(cor: Int, w: Float = 0.8f) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cor; style = Paint.Style.STROKE; strokeWidth = w }
    private fun km(v: Double) = DecimalFormat("#,##0.0", DecimalFormatSymbols(ptBR)).format(v)
    private fun horasPdf(min: Int) = if (min < 60) "$min min" else "${min / 60} h" + (min % 60).takeIf { it > 0 }?.let { " %02d".format(Locale.ROOT, it) }.orEmpty()

    @Suppress("unused")
    private fun pluralCorridas(n: Int) = plural(n, "corrida", "corridas")
}
