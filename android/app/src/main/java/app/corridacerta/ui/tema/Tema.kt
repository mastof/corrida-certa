package app.corridacerta.ui.tema

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/** Espaço: base 8 (DESIGN.md, parte 5). 4 só dentro de componente pequeno. */
object Espaco {
    val meio = 4.dp
    val e1 = 8.dp
    val e2 = 16.dp
    val e3 = 24.dp
    val e4 = 32.dp
    val e5 = 40.dp
    val e6 = 48.dp
    val e8 = 64.dp
    val alvo = 44.dp
    val alvoCta = 56.dp
}

/** Um raio por família de objeto. */
object Raio {
    val controle = RoundedCornerShape(10.dp)
    val card = RoundedCornerShape(16.dp)
    val folha = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val pilula = RoundedCornerShape(percent = 50)
}

private val LocalCores = staticCompositionLocalOf { CoresEscuro }

/** Acesso aos tokens: `Corrida.cores.tinta`. */
object Corrida {
    val cores: CorridaCores
        @Composable @ReadOnlyComposable get() = LocalCores.current
}

@Composable
fun CorridaTema(escuro: Boolean = isSystemInDarkTheme(), conteudo: @Composable () -> Unit) {
    CompositionLocalProvider(LocalCores provides if (escuro) CoresEscuro else CoresClaro, content = conteudo)
}
