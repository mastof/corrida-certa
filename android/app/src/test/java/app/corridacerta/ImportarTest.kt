package app.corridacerta

import app.corridacerta.dados.Achada
import app.corridacerta.dados.Corrida
import app.corridacerta.dados.ImportarExtrato
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ImportarTest {
    private val sp = ZoneId.of("America/Sao_Paulo")

    @Test
    fun `csv no estilo do pacote de dados em ingles com milhas e UTC`() {
        val csv = """
            City,Product Type,Trip or Order Status,Request Time,Begin Trip Time,Begin Trip Lat,Begin Trip Address,Dropoff Time,Distance (miles),Fare Amount,Fare Currency
            São Paulo,UberX,COMPLETED,2026-12-04 01:10:00 +0000 UTC,2026-12-04 01:15:00 +0000 UTC,-23.5,"Rua A, 10",2026-12-04 01:40:00 +0000 UTC,11.31,46.70,BRL
            São Paulo,UberX,CANCELED,2026-12-04 00:30:00 +0000 UTC,,,,,0,0,BRL
            São Paulo,UberX,COMPLETED,2026-12-04 00:20:00 +0000 UTC,2026-12-04 00:30:00 +0000 UTC,-23.5,"Rua B, 20",2026-12-04 00:44:00 +0000 UTC,2.73,12.10,BRL
        """.trimIndent()
        val l = ImportarExtrato.lerCsv(csv, sp)
        assertEquals(2, l.corridas.size)
        assertEquals(1, l.ignoradas)
        val a = l.corridas[0]
        assertEquals(Instant.parse("2026-12-04T01:15:00Z"), a.em)
        assertEquals(46.70, a.valor, 1e-9)
        assertEquals(18.2, a.km!!, 0.01) // 11,31 milhas
        assertEquals(25, a.minutos) // fim − início
    }

    @Test
    fun `planilha em portugues com ponto e virgula, data e hora separadas e valor com R$`() {
        val csv = """
            Data;Hora;Plataforma;Valor;Distância (km);Duração;Situação
            04/12/2026;22:15;99;R$ 46,70;18,2;35 min;Concluída
            04/12/2026;21:30;99;"R$ 1.012,10";4,4;00:12:40;Concluída
            04/12/2026;19:02;99;R$ 15,80;;;Concluída
            04/12/2026;18:00;99;R$ 9,00;3;10;Cancelada pelo passageiro
        """.trimIndent()
        val l = ImportarExtrato.lerCsv(csv, sp)
        assertEquals(3, l.corridas.size)
        assertEquals(LocalDate.of(2026, 12, 4).atTime(22, 15).atZone(sp).toInstant(), l.corridas[0].em)
        assertEquals(35, l.corridas[0].minutos)
        assertEquals(1012.10, l.corridas[1].valor, 1e-9)
        assertEquals(13, l.corridas[1].minutos)
        assertNull(l.corridas[2].km)
    }

    @Test
    fun `sem coluna de data ou de valor nao inventa corrida`() {
        val l = ImportarExtrato.lerCsv("nome,cidade\nAna,SP\nBia,RJ", sp)
        assertEquals(0, l.corridas.size)
    }

    @Test
    fun `zip usa a planilha com mais corridas`() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("Uber Data/Account/profile.csv")); z.write("Name,Email\nAna,a@x".toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("Uber Data/Driver/trips.csv"))
                z.write("Begin Trip Time,Fare Amount,Distance (miles)\n2026-12-04 01:15:00 +0000 UTC,46.70,11.31\n2026-12-04 00:30:00 +0000 UTC,12.10,2.73\n".toByteArray())
                z.closeEntry()
            }
        }.toByteArray()
        val l = ImportarExtrato.lerArquivo("dados.zip", bytes.inputStream(), sp)
        assertEquals(2, l.corridas.size)
        assertEquals("trips.csv", l.arquivo)
    }

    @Test
    fun `numeros nos formatos brasileiro e americano`() {
        assertEquals(1234.56, ImportarExtrato.numero("R$ 1.234,56")!!, 1e-9)
        assertEquals(1234.56, ImportarExtrato.numero("1,234.56")!!, 1e-9)
        assertEquals(46.7, ImportarExtrato.numero("46.70")!!, 1e-9)
        assertEquals(12.1, ImportarExtrato.numero("12,1 km")!!, 1e-9)
        assertEquals(65, ImportarExtrato.duracao("1h 05min"))
        assertEquals(16, ImportarExtrato.duracao("930", emSegundos = true))
    }

    @Test
    fun `print da tela de ganhos com data, horas, valores e linha de total`() {
        val linhas = listOf(
            "Ganhos",
            "Total da semana R$ 512,40",
            "qui., 4 de dez.",
            "UberX 22:15 R$ 46,70",
            "18,2 km · 35 min",
            "UberX 21:30 R$ 12,10",
            "Comfort 19:02",
            "R$ 15,80",
            "03/12",
            "UberX 23:50 R$ 30,00",
        )
        val l = ImportarExtrato.lerPrint(linhas, LocalDate.of(2026, 12, 6), sp)
        assertEquals(4, l.corridas.size)
        val primeira = l.corridas[0]
        assertEquals(LocalDate.of(2026, 12, 4).atTime(22, 15).atZone(sp).toInstant(), primeira.em)
        assertEquals(18.2, primeira.km!!, 1e-9)
        assertEquals(35, primeira.minutos)
        assertNull(l.corridas[1].km) // não pega o km da corrida de cima nem de baixo
        assertEquals(15.80, l.corridas[2].valor, 1e-9)
        assertEquals(LocalDate.of(2026, 12, 3).atTime(23, 50).atZone(sp).toInstant(), l.corridas[3].em)
    }

    @Test
    fun `print de dezembro lido em janeiro fica no ano anterior`() {
        val l = ImportarExtrato.lerPrint(listOf("30/12", "10:00 R$ 20,00"), LocalDate.of(2027, 1, 2), sp)
        assertEquals(LocalDate.of(2026, 12, 30).atTime(10, 0).atZone(sp).toInstant(), l.corridas.single().em)
    }

    @Test
    fun `previa tira as que ja estao no extrato e as repetidas no arquivo`() {
        val t = Instant.parse("2026-12-04T22:15:00Z")
        val lidas = listOf(
            Achada(t, 46.70, 18.2),
            Achada(t.plusSeconds(60), 46.70, 18.2), // mesma corrida duas vezes no arquivo
            Achada(t.plusSeconds(3600), 12.10, null),
            Achada(t.plusSeconds(7200), 30.00, 9.0),
        )
        val extrato = listOf(Corrida("x", t.plusSeconds(7200 + 120).toString(), "uber", 30.00, 9.0, origin = "tela"))
        val p = ImportarExtrato.previa(lidas, "Uber", extrato)
        assertEquals(2, p.repetidas)
        assertEquals(1, p.comKm.size)
        assertEquals(1, p.semKm.size)
        assertEquals(2, p.novas)
    }

    @Test
    fun `id estavel para nao duplicar ao importar de novo`() {
        val a = Achada(Instant.parse("2026-12-04T22:15:00Z"), 46.70, 18.2)
        assertEquals(ImportarExtrato.id("Uber", a), ImportarExtrato.id("uber", a.copy(km = 10.0)))
        assertNotEquals(ImportarExtrato.id("Uber", a), ImportarExtrato.id("99", a))
        java.util.UUID.fromString(ImportarExtrato.id("Uber", a)) // o servidor só aceita UUID
        val c = ImportarExtrato.comoCorrida("Uber", a)
        assertEquals("importada", c.origin)
        assertEquals(18.2, c.distanceKm, 1e-9)
    }

    @Test
    fun `planilha so com a data - entregas de valor fixo no mesmo dia sao varias, com ids diferentes`() {
        val csv = """
            Data;Valor
            04/12/2026;R$ 7,00
            04/12/2026;R$ 7,00
            04/12/2026;R$ 7,00
            05/12/2026;R$ 9,50
        """.trimIndent()
        val l = ImportarExtrato.lerCsv(csv, sp)
        assertEquals(listOf(1, 2, 3, 4), l.corridas.map { it.linhaSemHora })
        val p = ImportarExtrato.previa(l.corridas, "iFood", emptyList())
        assertEquals(4, p.novas)
        assertEquals(0, p.repetidas)
        assertEquals(4, p.todas.map { ImportarExtrato.id("iFood", it) }.toSet().size)
        // importar de novo: cada uma do extrato casa com uma só do arquivo
        val jaImportadas = p.todas.take(2).map { ImportarExtrato.comoCorrida("iFood", it) }
        val outraVez = ImportarExtrato.previa(l.corridas, "iFood", jaImportadas)
        assertEquals(2, outraVez.repetidas)
        assertEquals(2, outraVez.novas)
    }

    @Test
    fun `horas com AM e PM`() {
        assertEquals(LocalDate.of(2026, 12, 4).atTime(22, 15).atZone(sp).toInstant(), ImportarExtrato.dataHora("12/4/2026 10:15 PM", sp))
        assertEquals(LocalDate.of(2026, 12, 4).atTime(0, 5).atZone(sp).toInstant(), ImportarExtrato.dataHora("12/04/2026 12:05 AM", sp))
        assertEquals(LocalDate.of(2026, 12, 4).atTime(12, 30).atZone(sp).toInstant(), ImportarExtrato.dataHora("12/4/2026, 12:30 p.m.", sp))
        assertEquals(LocalDate.of(2026, 12, 4).atTime(13, 0).atZone(sp).toInstant(), ImportarExtrato.dataHora("2026-12-04 1:00 PM", sp))
        // sem AM/PM continua dia/mês; mês/dia só quando dia/mês não existe
        assertEquals(LocalDate.of(2026, 4, 12).atTime(22, 15).atZone(sp).toInstant(), ImportarExtrato.dataHora("12/04/2026 22:15", sp))
        assertEquals(LocalDate.of(2026, 12, 25).atTime(12, 0).atZone(sp).toInstant(), ImportarExtrato.dataHora("12/25/2026", sp))
        // UTC continua valendo
        assertEquals(Instant.parse("2026-12-04T01:15:00Z"), ImportarExtrato.dataHora("2026-12-04 01:15:00 +0000 UTC", sp))
    }
}
