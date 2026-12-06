package app.corridacerta.ui.componentes

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.core.net.toUri
import app.corridacerta.BuildConfig
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Tipos

/**
 * Termos de uso, política de privacidade e "apagar sua conta": páginas do
 * servidor (backend/src/legal), abertas no navegador. O mesmo endereço vai na
 * ficha da Play Store.
 */
enum class PaginaLegal(val caminho: String, val nome: String) {
    Termos("termos", "Termos de uso"),
    Privacidade("privacidade", "Política de privacidade"),
    ApagarConta("conta/apagar", "Apagar sua conta"),
    ;

    val endereco: String get() = BuildConfig.API_URL.trimEnd('/') + "/" + caminho
}

/** Abre no navegador. Falso se não houver navegador no celular. */
fun abrirPaginaLegal(contexto: Context, pagina: PaginaLegal): Boolean = try {
    contexto.startActivity(Intent(Intent.ACTION_VIEW, pagina.endereco.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: android.content.ActivityNotFoundException) {
    false
}

/** "Termos de uso · Política de privacidade", cada um com alvo de 44 dp. */
@Composable
fun LinksLegais(modifier: Modifier = Modifier) {
    val c = Corrida.cores
    val contexto = LocalContext.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Espaco.e2), verticalAlignment = Alignment.CenterVertically) {
        for (p in listOf(PaginaLegal.Termos, PaginaLegal.Privacidade)) {
            Box(
                Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClickLabel = "Abrir ${p.nome}") { abrirPaginaLegal(contexto, p) },
                contentAlignment = Alignment.CenterStart,
            ) { BasicText(p.nome, style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold)) }
        }
    }
}
