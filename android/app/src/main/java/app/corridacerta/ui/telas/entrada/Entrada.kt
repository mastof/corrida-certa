package app.corridacerta.ui.telas.entrada

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.corridacerta.ui.componentes.BotaoAcao
import app.corridacerta.ui.componentes.BotaoInfo
import app.corridacerta.ui.componentes.BotaoLinha
import app.corridacerta.ui.componentes.TopicoInfo
import app.corridacerta.ui.componentes.Icone
import app.corridacerta.ui.componentes.Icones
import app.corridacerta.ui.componentes.Moldura
import app.corridacerta.ui.componentes.Sobrelinha
import app.corridacerta.ui.telas.combustivel.Aviso
import app.corridacerta.ui.telas.combustivel.BotaoIcone
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.Escala
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.tema.Raio
import app.corridacerta.ui.tema.Tipos
import kotlinx.coroutines.launch

/** Mesma regra do backend (backend/src/domain/conta.ts). */
const val SENHA_MINIMA = 8
internal fun pareceEmail(t: String) = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(t.trim())

/** Resumo dos termos e da privacidade, aberto no "i" ao lado do aceite. */
private val RESUMO_TERMOS = listOf(
    TopicoInfo("É um resumo", "Em poucas palavras, o que o Corrida Certa guarda e para quê. Seus dados não são vendidos e o app não tem anúncio."),
    TopicoInfo("Sua conta", "E-mail e senha, para entrar e recuperar a senha. Nome e foto são opcionais e aparecem nas suas avaliações e nos preços que você informa."),
    TopicoInfo("Corridas e veículo", "As corridas que você salva e a configuração do veículo ficam na sua conta, para voltar se você trocar de celular. Outros motoristas não veem."),
    TopicoInfo("Localização", "Só para achar postos e preços perto de você, conferir que você está no posto ao informar um preço e, se você pedir, marcar de onde saiu numa corrida particular. O app não acompanha você em segundo plano."),
    TopicoInfo("Leitura da tela e dos avisos", "Opcional. Acontece no celular, só nos apps das plataformas que você escolher, e o texto lido não sai dele. Só a corrida que entra no extrato vai para a sua conta."),
    TopicoInfo("Relatório de erros", "Quando o app dá erro, ele manda o que deu errado e, se você deixar, um print da tela do próprio app (nunca de outro). Dá para tirar o print em Perfil › Configuração."),
)

/** Primeira vez: o que é o app e os dois caminhos. */
@Composable
fun TelaBoasVindas(aoCriar: () -> Unit, aoEntrar: () -> Unit) {
    val c = Corrida.cores
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Espaco.e2, vertical = Espaco.e6),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        Spacer(Modifier.height(Espaco.e3))
        Sobrelinha("Grátis · código aberto")
        BasicText(
            buildAnnotatedString { append("Corrida Certa"); withStyle(SpanStyle(color = c.acaoTinta)) { append(".") } },
            style = Tipos.display.copy(color = c.tinta, fontSize = Escala.t5),
            modifier = Modifier.semantics { heading() },
        )
        BasicText("Quanto sobra de verdade em cada corrida, depois do combustível e do desgaste do seu veículo.", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.t1))
        Column(
            Modifier.fillMaxWidth().background(c.superficie, Raio.card).border(1.dp, c.linha, Raio.card).padding(Espaco.e2),
            verticalArrangement = Arrangement.spacedBy(Espaco.e2),
        ) {
            listOf(
                "Extrato das suas corridas com o lucro de cada uma",
                "Combustível mais barato perto, conferido por motoristas",
                "Custo por km do seu carro ou moto",
            ).forEachIndexed { i, t ->
                Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                    BasicText("${i + 1}", style = Tipos.numero.copy(color = c.acaoTinta, fontSize = Escala.t1))
                    BasicText(t, style = Tipos.corpo.copy(color = c.tinta))
                }
            }
        }
        Spacer(Modifier.height(Espaco.e3))
        BotaoAcao("Criar conta", aoCriar)
        BotaoLinha("Já tenho conta · Entrar", aoEntrar, Modifier.fillMaxWidth())
        BasicText("Sem anúncio e sem venda de dados", style = Tipos.corpo.copy(color = c.tinta2, fontSize = Escala.rotulo, textAlign = TextAlign.Center), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun TelaCriarConta(dep: Dependencias, aoVoltar: () -> Unit, aoEntrar: () -> Unit, aoCriada: () -> Unit) {
    val c = Corrida.cores
    val escopo = rememberCoroutineScope()
    // e-mail e aceite voltam depois de girar a tela; a senha não fica guardada
    var email by rememberSaveable { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    var termos by rememberSaveable { mutableStateOf(false) }
    var enviando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    val pronto = pareceEmail(email) && senha.length >= SENHA_MINIMA && termos

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar", aoVoltar)
        Moldura("Conta · passo 1 de 2", "Crie sua conta", "Seu extrato e seu veículo ficam guardados e voltam se você trocar de celular.")
        CampoTexto("E-mail", email, { email = it.trim() }, KeyboardType.Email, ajuda = "É o seu login, e serve para recuperar a senha")
        CampoSenha("Senha", senha, { senha = it }, regraOk = senha.length >= SENHA_MINIMA)
        Row(verticalAlignment = Alignment.Top) {
            Row(
                Modifier.weight(1f).heightIn(min = Espaco.alvo).toggleable(termos, role = Role.Checkbox) { termos = it },
                horizontalArrangement = Arrangement.spacedBy(Espaco.e1),
                verticalAlignment = Alignment.Top,
            ) {
                // marcado em tinta com o visto em fundo: o amarelo é do botão
                Box(
                    Modifier.size(24.dp).background(if (termos) c.tinta else c.rebaixo, Raio.controle).border(1.5.dp, if (termos) c.tinta else c.linhaForte, Raio.controle),
                    contentAlignment = Alignment.Center,
                ) { if (termos) Icone(Icones.ok, c.fundo, tamanho = 16.dp) }
                BasicText("Li e aceito os termos de uso e a política de privacidade. Seus dados não são vendidos.", style = Tipos.corpo.copy(color = c.tinta2), modifier = Modifier.weight(1f))
            }
            BotaoInfo("Termos e privacidade", RESUMO_TERMOS)
        }
        // o texto inteiro, no navegador (o "i" é só o resumo)
        app.corridacerta.ui.componentes.LinksLegais(Modifier.padding(start = 32.dp))
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { erro?.let { Aviso(it, cor = c.erro) } }
        when {
            enviando -> BotaoLinha("Criando…", {}, Modifier.fillMaxWidth(), enabled = false)
            pronto -> BotaoAcao("Criar conta e configurar", {
                escopo.launch {
                    enviando = true
                    erro = null
                    try {
                        dep.conta.registrar(email, senha)
                        aoCriada()
                    } catch (e: Exception) {
                        erro = mensagemDeErro(e)
                    } finally {
                        enviando = false
                    }
                }
            })
            else -> BotaoLinha("Preencha e-mail, senha e aceite os termos", {}, Modifier.fillMaxWidth(), enabled = false)
        }
        Linkzinho("Já tem conta? ", "Entrar", aoEntrar)
    }
}

@Composable
fun TelaEntrar(dep: Dependencias, aoVoltar: () -> Unit, aoCriar: () -> Unit, aoEsqueci: (String) -> Unit = {}, aoEntrou: () -> Unit) {
    val c = Corrida.cores
    val escopo = rememberCoroutineScope()
    // sessão acabou (senha trocada em outro celular): o e-mail já vem preenchido e o motivo aparece
    val expirou = dep.conta.sessaoExpirada.collectAsState().value || dep.conta.precisaEntrar
    var email by rememberSaveable { mutableStateOf(dep.conta.email ?: "") }
    var senha by remember { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf(if (expirou) "Sua sessão acabou. Entre de novo para continuar de onde parou." else null) }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = Espaco.e2, end = Espaco.e2, top = Espaco.e1, bottom = Espaco.e3),
        verticalArrangement = Arrangement.spacedBy(Espaco.e3),
    ) {
        BotaoIcone(Icones.voltar, "Voltar", aoVoltar)
        Moldura("Conta", "Bom te ver de novo", "Seu extrato, seu veículo e seus pontos voltam com você.")
        CampoTexto("E-mail", email, { email = it.trim() }, KeyboardType.Email)
        Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
            CampoSenha("Senha", senha, { senha = it }, regraOk = null)
            Box(Modifier.heightIn(min = Espaco.alvo).clickable(role = Role.Button) { aoEsqueci(email) }, contentAlignment = Alignment.CenterStart) {
                BasicText("Esqueci a senha", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold))
            }
        }
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            erro?.let { Aviso(it, cor = c.erro) }
            aviso?.let { Aviso(it) }
        }
        when {
            enviando -> BotaoLinha("Entrando…", {}, Modifier.fillMaxWidth(), enabled = false)
            pareceEmail(email) && senha.isNotEmpty() -> BotaoAcao("Entrar", {
                escopo.launch {
                    enviando = true
                    erro = null
                    try {
                        dep.conta.entrar(email, senha)
                        aoEntrou()
                    } catch (e: Exception) {
                        erro = mensagemDeErro(e)
                    } finally {
                        enviando = false
                    }
                }
            })
            else -> BotaoLinha("Preencha e-mail e senha", {}, Modifier.fillMaxWidth(), enabled = false)
        }
        Linkzinho("Primeira vez? ", "Criar conta", aoCriar)
    }
}

@Composable
private fun Linkzinho(texto: String, link: String, aoTocar: () -> Unit) {
    val c = Corrida.cores
    Box(Modifier.fillMaxWidth().heightIn(min = Espaco.alvo).clickable(role = Role.Button, onClick = aoTocar), contentAlignment = Alignment.Center) {
        BasicText(
            buildAnnotatedString {
                append(texto)
                withStyle(SpanStyle(color = c.info, fontWeight = FontWeight.SemiBold)) { append(link) }
            },
            style = Tipos.corpo.copy(color = c.tinta2),
        )
    }
}

@Composable
fun CampoTexto(rotulo: String, valor: String, aoMudar: (String) -> Unit, teclado: KeyboardType = KeyboardType.Text, ajuda: String? = null) {
    val c = Corrida.cores
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta2))
        BasicTextField(
            value = valor,
            onValueChange = aoMudar,
            singleLine = true,
            textStyle = Tipos.corpo.copy(color = c.tinta, fontSize = Escala.t1),
            cursorBrush = SolidColor(c.tinta),
            keyboardOptions = KeyboardOptions(keyboardType = teclado, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = rotulo },
            decorationBox = { campo ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(horizontal = Espaco.e2),
                    contentAlignment = Alignment.CenterStart,
                ) { campo() }
            },
        )
        ajuda?.let { BasicText(it, style = Tipos.corpo.copy(color = c.tinta3, fontSize = Escala.rotulo, lineHeight = Escala.t1)) }
    }
}

/** Senha com "Mostrar"; `regraOk` != null mostra a regra dos 8 caracteres. */
@Composable
fun CampoSenha(rotulo: String, valor: String, aoMudar: (String) -> Unit, regraOk: Boolean?) {
    val c = Corrida.cores
    var mostrar by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Espaco.meio)) {
        BasicText(rotulo, style = Tipos.corpo.copy(color = c.tinta2))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).background(c.rebaixo, Raio.controle).border(1.dp, c.linhaForte, Raio.controle).padding(start = Espaco.e2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = valor,
                onValueChange = aoMudar,
                singleLine = true,
                textStyle = Tipos.corpo.copy(color = c.tinta, fontSize = Escala.t1),
                cursorBrush = SolidColor(c.tinta),
                visualTransformation = if (mostrar) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f).semantics { contentDescription = rotulo },
            )
            Box(
                Modifier.heightIn(min = 56.dp).clickable(role = Role.Button, onClickLabel = if (mostrar) "Ocultar senha" else "Mostrar senha") { mostrar = !mostrar }.padding(horizontal = Espaco.e2),
                contentAlignment = Alignment.Center,
            ) { BasicText(if (mostrar) "Ocultar" else "Mostrar", style = Tipos.corpo.copy(color = c.info, fontWeight = FontWeight.SemiBold)) }
        }
        if (regraOk != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaco.meio)) {
                Icone(Icones.ok, if (regraOk) c.ok else c.tinta3, tamanho = 14.dp)
                BasicText("$SENHA_MINIMA ou mais caracteres", style = Tipos.corpo.copy(color = if (regraOk) c.ok else c.tinta3, fontSize = Escala.rotulo))
            }
        }
    }
}
