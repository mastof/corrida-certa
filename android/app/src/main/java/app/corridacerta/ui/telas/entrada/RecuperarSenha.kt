package app.corridacerta.ui.telas.entrada

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Espera para pedir outro código (o servidor também limita: 3 a cada 15 minutos). */
private const val REENVIO_S = 60

/**
 * Esqueci a senha, em duas etapas: o e-mail (o servidor manda um código de 6
 * dígitos) e depois o código com a senha nova. Ao trocar, já entra; os outros
 * celulares saem da conta.
 */
@Composable
fun TelaRecuperarSenha(dep: Dependencias, emailInicial: String, aoVoltar: () -> Unit, aoEntrou: () -> Unit) {
    // a etapa e o e-mail voltam depois de girar a tela
    var email by rememberSaveable { mutableStateOf(emailInicial.trim()) }
    var codigoEnviado by rememberSaveable { mutableStateOf(false) }
    if (!codigoEnviado) {
        EtapaEmail(dep, email, { email = it }, aoVoltar) { codigoEnviado = true }
    } else {
        BackHandler { codigoEnviado = false }
        EtapaCodigo(dep, email, aoTrocarEmail = { codigoEnviado = false }, aoEntrou = aoEntrou)
    }
}

@Composable
private fun EtapaEmail(dep: Dependencias, email: String, aoMudar: (String) -> Unit, aoVoltar: () -> Unit, aoEnviado: () -> Unit) {
    val c = Corrida.cores
    val escopo = rememberCoroutineScope()
    var enviando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar para entrar", aoVoltar)
        Moldura("Conta · esqueci a senha", "Qual é o seu e-mail", "Mandamos um código de 6 dígitos para você criar uma senha nova.", fim = "?")
        CampoTexto("E-mail da conta", email, { aoMudar(it.trim()) }, KeyboardType.Email)
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { erro?.let { Aviso(it, cor = c.erro) } }
        when {
            enviando -> BotaoLinha("Enviando o código…", {}, Modifier.fillMaxWidth(), enabled = false)
            pareceEmail(email) -> BotaoAcao("Enviar código", {
                escopo.launch {
                    enviando = true
                    erro = null
                    try {
                        dep.conta.pedirCodigo(email)
                        aoEnviado()
                    } catch (e: Exception) {
                        erro = mensagemDeErro(e)
                    } finally {
                        enviando = false
                    }
                }
            })
            else -> BotaoLinha("Digite o e-mail da conta", {}, Modifier.fillMaxWidth(), enabled = false)
        }
        BasicText(
            "O código chega em alguns minutos. Confira também a caixa de spam.",
            style = Tipos.corpo.copy(color = c.tinta2, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EtapaCodigo(dep: Dependencias, email: String, aoTrocarEmail: () -> Unit, aoEntrou: () -> Unit) {
    val c = Corrida.cores
    val escopo = rememberCoroutineScope()
    var codigo by rememberSaveable { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var espera by remember { mutableIntStateOf(REENVIO_S) }
    LaunchedEffect(espera > 0) { while (espera > 0) { delay(1000); espera-- } }
    val pronto = codigo.length == 6 && senha.length >= SENHA_MINIMA

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar e trocar o e-mail", aoTrocarEmail)
        Moldura("Conta · esqueci a senha", "Confira seu e-mail", "O código de 6 dígitos vale por 15 minutos")
        BasicText("Se existe uma conta com $email, o código chegou lá. Veja também a caixa de spam.", style = Tipos.corpo.copy(color = Corrida.cores.tinta2))

        Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
            BasicText("Código do e-mail", style = Tipos.corpo.copy(color = c.tinta2))
            BasicTextField(
                value = codigo,
                onValueChange = { novo -> codigo = novo.filter(Char::isDigit).take(6) },
                singleLine = true,
                textStyle = Tipos.numero.copy(color = c.tinta, fontSize = Escala.t3, letterSpacing = 0.3.em, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(c.tinta),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Código de 6 dígitos" },
                decorationBox = { campo ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(horizontal = Espaco.e2),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (codigo.isEmpty()) BasicText("000000", style = Tipos.numero.copy(color = c.tinta3, fontSize = Escala.t3, letterSpacing = 0.3.em))
                        campo()
                    }
                },
            )
        }
        CampoSenha("Senha nova", senha, { senha = it }, regraOk = senha.length >= SENHA_MINIMA)
        BasicText(
            "Ao trocar a senha, o app sai da sua conta nos outros celulares.",
            style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo),
        )

        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            erro?.let { Aviso(it, cor = c.erro) }
            aviso?.let { Aviso(it) }
        }
        when {
            enviando -> BotaoLinha("Trocando a senha…", {}, Modifier.fillMaxWidth(), enabled = false)
            pronto -> BotaoAcao("Criar senha nova e entrar", {
                escopo.launch {
                    enviando = true
                    erro = null
                    try {
                        dep.conta.redefinirSenha(email, codigo, senha)
                        aoEntrou()
                    } catch (e: Exception) {
                        erro = mensagemDeErro(e)
                    } finally {
                        enviando = false
                    }
                }
            })
            codigo.length < 6 -> BotaoLinha("Digite os 6 dígitos do código", {}, Modifier.fillMaxWidth(), enabled = false)
            else -> BotaoLinha("Senha nova com $SENHA_MINIMA ou mais caracteres", {}, Modifier.fillMaxWidth(), enabled = false)
        }

        Box(
            Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).clickable(enabled = espera == 0, role = Role.Button) {
                escopo.launch {
                    erro = null
                    aviso = try {
                        dep.conta.pedirCodigo(email)
                        espera = REENVIO_S
                        "Mandamos outro código. O anterior não vale mais."
                    } catch (e: Exception) {
                        erro = mensagemDeErro(e)
                        null
                    }
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                if (espera > 0) "Pedir outro código em ${espera}s" else "Não chegou? Pedir outro código",
                style = Tipos.corpo.copy(color = if (espera > 0) c.tinta3 else c.info, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}
