package app.corridacerta.ui.tema

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Espelho de design/tokens.css (mesmos nomes, mesmos valores).
 * O teste TokensTest compara os dois: mudou lá, tem que mudar aqui.
 */
@Immutable
data class CorridaCores(
    val fundo: Color,
    val superficie: Color,
    val rebaixo: Color,
    val tinta: Color,
    val tinta2: Color,
    val tinta3: Color,
    val linha: Color,
    val linhaForte: Color,
    val acao: Color,
    val acaoTexto: Color,
    val acaoBorda: Color,
    val acaoTinta: Color,
    val ok: Color,
    val alerta: Color,
    val erro: Color,
    val info: Color,
    val foco: Color,
    val escuro: Boolean,
)

/** Cimento claro: para ler no sol. */
val CoresClaro = CorridaCores(
    fundo = Color(0xFFEEEDE8),
    superficie = Color(0xFFFAF9F6),
    rebaixo = Color(0xFFE4E2DC),
    tinta = Color(0xFF16171A),
    tinta2 = Color(0xFF45474B),
    tinta3 = Color(0xFF5C5E62),
    linha = Color(0x1A16171A),      // rgba(22,23,26,0.10)
    linhaForte = Color(0x3816171A), // rgba(22,23,26,0.22)
    acao = Color(0xFFE5AE14),
    acaoTexto = Color(0xFF16171A),
    acaoBorda = Color(0xFF16171A),
    acaoTinta = Color(0xFF7A5900),
    ok = Color(0xFF246E41),
    alerta = Color(0xFF9E4716),
    erro = Color(0xFFB42A22),
    info = Color(0xFF2A5CA8),
    foco = Color(0xFF2A5CA8),
    escuro = false,
)

/** Asfalto de noite. */
val CoresEscuro = CorridaCores(
    fundo = Color(0xFF101113),
    superficie = Color(0xFF18191C),
    rebaixo = Color(0xFF212327),
    tinta = Color(0xFFF0EFE9),
    tinta2 = Color(0xFFB8B9B5),
    tinta3 = Color(0xFF8E908D),
    linha = Color(0x14F0EFE9),      // rgba(240,239,233,0.08)
    linhaForte = Color(0x2EF0EFE9), // rgba(240,239,233,0.18)
    acao = Color(0xFFF0C02E),
    acaoTexto = Color(0xFF101113),
    acaoBorda = Color(0xFFF0C02E),
    acaoTinta = Color(0xFFF0C02E),
    ok = Color(0xFF6CCB93),
    alerta = Color(0xFFEE9155),
    erro = Color(0xFFF08378),
    info = Color(0xFF8AB0EE),
    foco = Color(0xFF8AB0EE),
    escuro = true,
)

/** Semáforo da corrida: igual nos dois temas; cada estado tem forma própria. */
object Sinal {
    val compensa = Color(0xFF1E7A47)
    val compensaTexto = Color(0xFFFFFFFF)
    val avaliar = Color(0xFFF0A43A)
    val avaliarTexto = Color(0xFF16171A)
    val nao = Color(0xFF8F231C)
    val naoTexto = Color(0xFFFFFFFF)
}
