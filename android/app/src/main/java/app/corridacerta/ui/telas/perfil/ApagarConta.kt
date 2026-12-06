package app.corridacerta.ui.telas.perfil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.componentes.PaginaLegal
import app.corridacerta.ui.componentes.abrirPaginaLegal
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import app.corridacerta.ui.telas.entrada.CampoSenha
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Tipos
import kotlinx.coroutines.launch

/**
 * Apagar a conta (LGPD art. 18; a Google Play exige que dê para fazer dentro do
 * app). Conta com e-mail confirma com a senha. Não há botão amarelo: apagar não
 * é a ação que a tela quer que a pessoa faça; o botão fica em linha.
 */
@Composable
internal fun TelaApagarConta(dep: Dependencias, aoVoltar: () -> Unit, aoApagada: () -> Unit) {
    val c = Corrida.cores
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val escopo = rememberCoroutineScope()
    val comEmail = dep.conta.email != null
    // a senha não vai para o estado salvo (rememberSaveable) de propósito
    var senha by remember { mutableStateOf("") }
    var apagando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    val pronto = !comEmail || senha.isNotEmpty()

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar ao perfil", aoVoltar)
        Moldura("Perfil · conta", "Apagar sua conta", "Não dá para desfazer")

        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            BasicText("Some da conta, para sempre", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
            BasicText("E-mail, senha, nome e foto; todas as corridas e o extrato; o veículo guardado na conta; os relatórios de erro e a posição em que você estava ao informar preços.", style = Tipos.corpo.copy(color = c.tinta2))
            BasicText("Fica, sem o seu nome", style = Tipos.corpo.copy(color = c.tinta, fontWeight = FontWeight.Bold))
            BasicText("Os preços, votos e avaliações que você publicou continuam no histórico dos postos, sem nome e sem foto.", style = Tipos.corpo.copy(color = c.tinta2))
        }

        Aviso("Apagar a conta não cancela o Pro na Google Play. Se você assina, cancele antes em Play Store › Pagamentos e assinaturas.")

        if (comEmail) CampoSenha("Sua senha, para confirmar", senha, { senha = it; erro = null }, regraOk = null)

        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { erro?.let { Aviso(it, cor = c.erro) } }

        when {
            apagando -> BotaoLinha("Apagando…", {}, Modifier.fillMaxWidth(), enabled = false)
            !pronto -> BotaoLinha("Digite a senha para apagar", {}, Modifier.fillMaxWidth(), enabled = false)
            else -> BotaoLinha("Apagar a conta", {
                escopo.launch {
                    apagando = true
                    erro = null
                    try {
                        dep.conta.apagarConta(if (comEmail) senha else null)
                        aoApagada()
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        erro = mensagemDeErro(e)
                    } finally {
                        apagando = false
                    }
                }
            }, Modifier.fillMaxWidth())
        }
        BotaoLinha("Ver o que acontece com cada dado", { abrirPaginaLegal(contexto, PaginaLegal.ApagarConta) }, Modifier.fillMaxWidth())
    }
}
