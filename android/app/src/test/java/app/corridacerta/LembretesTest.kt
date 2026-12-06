package app.corridacerta

import app.corridacerta.dados.Lembrete
import app.corridacerta.dados.RotasOsrm
import app.corridacerta.lembretes.fase
import app.corridacerta.lembretes.textoDoLembrete
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LembretesTest {
    @Test
    fun `avisa a 500 km e quando passa do prazo`() {
        assertNull(fase(Lembrete("Troca de óleo", 501, 60_000)))
        assertEquals("perto", fase(Lembrete("Troca de óleo", 500, 60_000)))
        assertEquals("vencido", fase(Lembrete("Troca de óleo", -1, 60_000)))
        assertEquals("Troca de óleo em cerca de 1.200 km", textoDoLembrete(Lembrete("Troca de óleo", 1200)))
        assertEquals("Revisão: passou cerca de 300 km do prazo", textoDoLembrete(Lembrete("Revisão", -300)))
    }

    @Test
    fun `tabela do OSRM vira distancias pela rua`() {
        val ok = Json.decodeFromString(JsonObject.serializer(), """{"code":"Ok","distances":[[0,1830.4,null]]}""")
        assertEquals(listOf(1830.4, null), RotasOsrm.lerTabela(ok, 2))
        val erro = Json.decodeFromString(JsonObject.serializer(), """{"code":"InvalidQuery"}""")
        assertNull(RotasOsrm.lerTabela(erro, 2))
    }
}
