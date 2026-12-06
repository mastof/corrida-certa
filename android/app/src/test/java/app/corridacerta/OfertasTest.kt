package app.corridacerta

import app.corridacerta.dados.AceiteDeOferta
import app.corridacerta.dados.LeitorOfertas
import app.corridacerta.dados.Sinal
import app.corridacerta.notificacoes.textoDoAvisoDeOferta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfertasTest {
    @Test
    fun `oferta no estilo uber - embarque e viagem entre parenteses`() {
        val o = LeitorOfertas.ler("Uber", listOf("UberX", "R$ 18,40", "4,9 ★", "4 min (1,2 km) de distância", "Rua Augusta, 1200", "Viagem de 15 min (6,3 km)", "Av. Paulista, 1578", "Aceitar"))!!
        assertEquals(18.40, o.valor, 1e-9)
        assertEquals(1.2, o.kmEmbarque!!, 1e-9)
        assertEquals(4, o.minEmbarque)
        assertEquals(6.3, o.kmViagem, 1e-9)
        assertEquals(15, o.minViagem)
        assertEquals(19, o.minTotal)
        assertEquals(7.5, o.kmTotal, 1e-9)
    }

    @Test
    fun `oferta no estilo 99 - metros ate o passageiro e adicional`() {
        val o = LeitorOfertas.ler("99", listOf("Nova corrida", "R$ 12,50", "+R$ 2,00 dinâmico", "800 m até o passageiro", "8,4 km de corrida · 22 min", "Toque para aceitar"))!!
        assertEquals(12.50, o.valor, 1e-9)
        assertEquals(0.8, o.kmEmbarque!!, 1e-9)
        assertEquals(8.4, o.kmViagem, 1e-9)
        assertEquals(22, o.minViagem)
    }

    @Test
    fun `sem pistas usa a ordem - primeiro embarque, depois viagem`() {
        val o = LeitorOfertas.ler("inDrive", listOf("R$ 25", "2 km", "10 km", "1 h 5 min", "Aceitar"))!!
        assertEquals(25.0, o.valor, 1e-9)
        assertEquals(2.0, o.kmEmbarque!!, 1e-9)
        assertEquals(10.0, o.kmViagem, 1e-9)
    }

    @Test
    fun `estimativa da plataforma por km nao vira o valor`() {
        // fragmento real da Uber no Brasil: "Est. de R$1,96/km" aparece no cartão da oferta
        val o = LeitorOfertas.ler("Uber", listOf("UberX", "Est. de R$1,96/km", "R$ 14,70", "5 min (1,8 km)", "Viagem de 13 min (5,7 km)", "Aceitar"))!!
        assertEquals(14.70, o.valor, 1e-9)
        assertEquals(5.7, o.kmViagem, 1e-9)
        assertNull(LeitorOfertas.ler("Uber", listOf("Como foi a viagem?", "R$ 14,70", "5,7 km", "Aceitar")))
    }

    @Test
    fun `telas que nao sao oferta ficam de fora`() {
        assertNull(LeitorOfertas.ler("Uber", listOf("Viagem concluída", "R$ 24,90", "8,4 km")))
        assertNull(LeitorOfertas.ler("Uber", listOf("Seus ganhos", "R$ 312,40", "Aceitar")))
        assertNull(LeitorOfertas.ler("Uber", listOf("Procurando viagens", "Você está online")))
        assertNull(LeitorOfertas.ler("Uber", listOf("Nova viagem", "Aceitar", "6 km"))) // sem valor
        assertNull(LeitorOfertas.ler("Uber", listOf("Nova viagem", "R$ 15,00", "Aceitar"))) // sem km
    }

    @Test
    fun `avaliacao usa a regra e o custo do veiculo`() {
        val o = LeitorOfertas.ler("Uber", listOf("R$ 18,40", "4 min (1,2 km) de distância", "Viagem de 15 min (6,3 km)", "Aceitar"))!!
        val a = LeitorOfertas.avaliar(o, custoKm = 0.75, minimoPorKm = 2.0)
        assertEquals(Sinal.Compensou, a.sinal) // 18,40 ÷ 7,5 km = 2,45/km
        assertEquals(18.40 / 7.5, a.recebidoPorKm!!, 1e-9)
        assertEquals(18.40 - 7.5 * 0.75, a.sobra!!, 1e-9)
        assertEquals((18.40 - 7.5 * 0.75) / (19 / 60.0), a.sobraPorHora!!, 1e-9)
        assertEquals(Sinal.NaoCompensou, LeitorOfertas.avaliar(o.copy(valor = 9.0), 0.75, 2.0).sinal)
        assertNull(LeitorOfertas.avaliar(o, null, 2.0).sobra)
    }

    @Test
    fun `aviso diz se compensa, se deve ser avaliada ou se nao compensa`() {
        val o = LeitorOfertas.ler("Uber", listOf("R$ 18,40", "4 min (1,2 km) de distância", "Viagem de 15 min (6,3 km)", "Aceitar"))!!
        val (t1, x1) = textoDoAvisoDeOferta(o, LeitorOfertas.avaliar(o, 0.75, 2.0))
        assertEquals("Essa corrida compensa", t1)
        assertEquals("Uber · R$ 18,40 · 7,5 km · R$ 2,45/km · sobra R$ 12,77 · R$ 40/h", x1)
        assertEquals("Essa corrida deve ser avaliada", textoDoAvisoDeOferta(o.copy(valor = 14.0), LeitorOfertas.avaliar(o.copy(valor = 14.0), null, 2.0)).first)
        assertEquals("Essa corrida não compensa", textoDoAvisoDeOferta(o.copy(valor = 9.0), LeitorOfertas.avaliar(o.copy(valor = 9.0), null, 2.0)).first)
    }

    @Test
    fun `tela de depois de aceitar vira corrida a conferir`() {
        assertEquals(true, LeitorOfertas.telaDeAceite(listOf("Encontro com Ana", "A caminho do passageiro")))
        assertEquals(true, LeitorOfertas.telaDeAceite(listOf("A caminho do passageiro")))
        assertEquals(true, LeitorOfertas.telaDeAceite(listOf("Ir para a coleta", "Restaurante")))
        assertEquals(false, LeitorOfertas.telaDeAceite(listOf("Nova viagem", "R$ 18,40", "A caminho", "Aceitar"))) // ainda é oferta
        assertEquals(false, LeitorOfertas.telaDeAceite(listOf("Procurando viagens", "Você está online")))
        // pistas genéricas também aparecem durante a corrida atual: não contam
        assertEquals(false, LeitorOfertas.telaDeAceite(listOf("A caminho", "Cheguei", "Iniciar viagem")))
        assertEquals(false, LeitorOfertas.telaDeAceite(listOf("Destino de Ana", "Embarque em 2 min")))
        val o = LeitorOfertas.ler("Uber", listOf("R$ 18,40", "4 min (1,2 km) de distância", "Viagem de 15 min (6,3 km)", "Aceitar"))!!
        val d = LeitorOfertas.comoDetectada(o, "com.ubercab.driver", "2026-12-06T12:00:00Z", "x1")
        val c = d.comoCorrida()
        assertEquals("tela", c.origin)
        assertEquals(6.3, c.distanceKm, 1e-9)
        assertEquals(1.2, c.pickupKm, 1e-9)
        assertEquals(19, c.minutes)
        assertEquals("Oferta aceita na tela · R$ 18,40 · 7,5 km · 19 min", d.trecho)
    }

    private val oferta = LeitorOfertas.ler("Uber", listOf("R$ 18,40", "4 min (1,2 km) de distância", "Viagem de 15 min (6,3 km)", "Aceitar"))!!

    @Test
    fun `aceite so quando a tela de indo buscar aparece depois da oferta`() {
        val a = AceiteDeOferta(60_000)
        assertNull(a.ler("Uber", null, false, 0)) // procurando viagens
        assertNull(a.ler("Uber", oferta, false, 1_000))
        assertNull(a.ler("Uber", oferta, false, 1_500)) // a mesma oferta lida de novo
        assertEquals(oferta, a.ler("Uber", null, true, 5_000)) // apareceu "a caminho do passageiro"
        assertNull(a.ler("Uber", null, true, 6_000)) // uma vez só
    }

    @Test
    fun `oferta em sequencia recusada a caminho do embarque atual nao vira corrida`() {
        val a = AceiteDeOferta(60_000)
        assertNull(a.ler("Uber", null, true, 0)) // já indo buscar o passageiro atual
        assertNull(a.ler("Uber", oferta, false, 1_000)) // chega outra oferta por cima
        assertNull(a.ler("Uber", null, true, 3_000)) // recusou: volta para a mesma tela
        assertNull(a.ler("Uber", null, true, 10_000))
    }

    @Test
    fun `depois da janela, de outro app ou sem a tela de aceite nao conta`() {
        val a = AceiteDeOferta(60_000)
        assertNull(a.ler("Uber", oferta, false, 0))
        assertNull(a.ler("99", null, true, 2_000)) // tela de outro app
        assertNull(a.ler("Uber", null, true, 61_000)) // passou de 1 min
        val b = AceiteDeOferta(60_000)
        assertNull(b.ler("Uber", oferta, false, 0))
        assertNull(b.ler("Uber", null, false, 2_000)) // recusou: voltou para "procurando"
        assertEquals(oferta, b.ler("Uber", null, true, 4_000)) // passou de não para sim depois da oferta
    }
}
