package app.corridacerta.ui.telas.pro

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.corridacerta.dados.Pro
import app.corridacerta.dados.RecursoPro

/**
 * Pedidos de Pro vindos de qualquer tela: o alerta de recurso Pro e a tela de
 * assinatura são desenhados uma vez só, por cima do app (MainActivity).
 */
object PedidoPro {
    /** Recurso tocado por quem não é Pro: mostra o alerta. */
    var alerta by mutableStateOf<RecursoPro?>(null)
    /** Tela do Pro aberta (com o recurso em destaque, se veio de um). */
    var tela by mutableStateOf(false)
    var destaque by mutableStateOf<RecursoPro?>(null)

    /** Libera e roda `acao`; sem Pro, mostra o alerta. */
    fun usar(c: Context, recurso: RecursoPro, acao: () -> Unit) {
        if (Pro.libera(c, recurso)) acao() else alerta = recurso
    }

    fun abrir(recurso: RecursoPro? = null) {
        destaque = recurso
        alerta = null
        tela = true
    }
}
