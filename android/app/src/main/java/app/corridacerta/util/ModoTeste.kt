package app.corridacerta.util

import app.corridacerta.BuildConfig

/**
 * App de desenvolvimento (debug) ou versão de teste para amigos (buildType
 * "teste"): libera o simulador de oferta, o aviso de teste das notificações e
 * o "testar relatório de erro". Só a versão de teste libera o Pro sem pagar e
 * já vem com a captura das telas ligada.
 */
object ModoTeste {
    val ligado: Boolean = BuildConfig.DEBUG || BuildConfig.TESTE
    val versaoDeTeste: Boolean = BuildConfig.TESTE
}
