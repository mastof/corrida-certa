package app.corridacerta

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import app.corridacerta.ui.telas.entrada.TelaBoasVindas
import app.corridacerta.ui.telas.entrada.TelaCriarConta
import app.corridacerta.ui.telas.entrada.TelaEntrar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.corridacerta.ui.componentes.Aba
import app.corridacerta.ui.componentes.BarraNavegacao
import app.corridacerta.ui.tema.Corrida
import app.corridacerta.ui.tema.CorridaTema
import app.corridacerta.ui.tema.Espaco
import app.corridacerta.ui.telas.combustivel.Dependencias
import app.corridacerta.ui.telas.combustivel.TelaCombustivel
import app.corridacerta.ui.telas.perfil.TelaPerfil

class MainActivity : ComponentActivity() {
    /** API, conta, assinatura e o resto vêm do app: sobrevivem a girar o celular (CorridaCertaApp). */
    private val aplicativo: CorridaCertaApp get() = application as CorridaCertaApp

    /** Ao voltar para o app: confere o Pro no servidor e manda de novo as compras da Play (renovação, outro celular). */
    override fun onResume() {
        super.onResume()
        val dep = aplicativo.dependencias
        if (!dep.conta.temConta) return
        lifecycleScope.launch {
            runCatching { dep.conta.perfil().pro?.let { app.corridacerta.dados.Pro.atualizar(applicationContext, it) } }
            if (dep.conta.temConta) dep.assinatura?.sincronizar()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dep = aplicativo.dependencias
        val veiculos = aplicativo.veiculos
        setContent {
            CorridaTema {
                Raiz(dep, veiculos)
            }
        }
    }
}

/** Primeira vez: conta e configuração em etapas; depois, o app com as abas. */
private enum class Fase { BoasVindas, CriarConta, Entrar, Recuperar, Configurar, App }

@Composable
private fun Raiz(dep: Dependencias, veiculos: app.corridacerta.dados.GuardaVeiculoSincronizada) {
    var fase by rememberSaveable {
        mutableStateOf(
            when {
                dep.conta.temConta -> Fase.App
                dep.conta.precisaEntrar -> Fase.Entrar // a sessão acabou com o app fechado
                else -> Fase.BoasVindas
            },
        )
    }
    // o servidor recusou o token da conta com e-mail: volta para "Entrar" (nada vai para conta anônima)
    val sessaoExpirada by dep.conta.sessaoExpirada.collectAsState()
    androidx.compose.runtime.LaunchedEffect(sessaoExpirada) {
        if (sessaoExpirada && fase == Fase.App) {
            app.corridacerta.ui.telas.pro.PedidoPro.tela = false
            fase = Fase.Entrar
        }
    }
    val escopo = rememberCoroutineScope()
    var emailEsqueci by rememberSaveable { mutableStateOf("") }
    val fundo = Modifier.fillMaxSize().background(Corrida.cores.fundo).statusBarsPadding().navigationBarsPadding()
    when (fase) {
        Fase.BoasVindas -> Box(fundo) { TelaBoasVindas(aoCriar = { fase = Fase.CriarConta }, aoEntrar = { fase = Fase.Entrar }) }
        Fase.CriarConta -> Box(fundo) {
            BackHandler { fase = Fase.BoasVindas }
            TelaCriarConta(dep, aoVoltar = { fase = Fase.BoasVindas }, aoEntrar = { fase = Fase.Entrar }) {
                // quem já tinha o veículo configurado (usava sem conta) leva junto
                veiculos.ler()?.let { veiculos.salvar(it) }
                fase = if (veiculos.ler()?.cadastrado == true) Fase.App else Fase.Configurar
            }
        }
        Fase.Entrar -> Box(fundo) {
            BackHandler { fase = Fase.BoasVindas }
            TelaEntrar(dep, aoVoltar = { fase = Fase.BoasVindas }, aoCriar = { fase = Fase.CriarConta }, aoEsqueci = { emailEsqueci = it; fase = Fase.Recuperar }) {
                escopo.launch {
                    val v = veiculos.baixar() ?: veiculos.ler()
                    fase = if (v?.cadastrado == true) Fase.App else Fase.Configurar
                }
            }
        }
        Fase.Recuperar -> Box(fundo) {
            BackHandler { fase = Fase.Entrar }
            app.corridacerta.ui.telas.entrada.TelaRecuperarSenha(dep, emailEsqueci, aoVoltar = { fase = Fase.Entrar }) {
                escopo.launch {
                    val v = veiculos.baixar() ?: veiculos.ler()
                    fase = if (v?.cadastrado == true) Fase.App else Fase.Configurar
                }
            }
        }
        Fase.Configurar -> Box(fundo) {
            app.corridacerta.ui.telas.veiculo.TelaVeiculo(dep, primeiraVez = true, aoSair = { fase = Fase.App }, aoConcluir = { fase = Fase.App })
        }
        Fase.App -> App(dep, aoSair = { fase = Fase.BoasVindas })
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun App(dep: Dependencias, aoSair: () -> Unit) {
    var aba by rememberSaveable { mutableStateOf(Aba.Combustivel) }
    // cada aba guarda o que estava aberto e digitado ao trocar de aba e ao girar o celular
    val estadoDasAbas = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    androidx.compose.runtime.SideEffect { app.corridacerta.erros.RelatorioErros.tela = aba.rotulo }
    Column(Modifier.fillMaxSize().background(Corrida.cores.fundo)) {
        Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
            estadoDasAbas.SaveableStateProvider(aba.name) {
                when (aba) {
                    // o mapa vai de ponta a ponta: a tela cuida da própria rolagem e margem
                    Aba.Combustivel -> TelaCombustivel(dep)
                    Aba.Corridas -> app.corridacerta.ui.telas.corridas.TelaCorridas(dep)
                    Aba.Ganhos -> app.corridacerta.ui.telas.ganhos.TelaGanhos(dep)
                    Aba.Perfil -> TelaPerfil(dep, aoSair)
                }
            }
        }
        // com o teclado aberto a barra some: assim o imePadding das telas mede certo e o campo fica à vista
        if (!WindowInsets.isImeVisible) BarraNavegacao(aba) { aba = it }
    }

    // Freemium: alerta de recurso Pro, aviso do fim do Pro e a tela de assinatura, por cima de tudo
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val pro by app.corridacerta.dados.Pro.estado.collectAsState()
    var avisoFim by remember { mutableStateOf<app.corridacerta.dados.AvisoPro?>(null) }
    androidx.compose.runtime.LaunchedEffect(pro) { if (avisoFim == null) avisoFim = app.corridacerta.dados.Pro.avisoPendente(contexto) }
    app.corridacerta.ui.telas.pro.PedidoPro.alerta?.let { r ->
        app.corridacerta.ui.telas.pro.AlertaPro(r, aoInscrever = { app.corridacerta.ui.telas.pro.PedidoPro.abrir(r) }, aoFechar = { app.corridacerta.ui.telas.pro.PedidoPro.alerta = null })
    }
    avisoFim?.let { a ->
        app.corridacerta.ui.telas.pro.AlertaFimPro(a, aoInscrever = { avisoFim = null; app.corridacerta.ui.telas.pro.PedidoPro.abrir() }, aoFechar = { avisoFim = null })
    }
    if (app.corridacerta.ui.telas.pro.PedidoPro.tela) {
        BackHandler { app.corridacerta.ui.telas.pro.PedidoPro.tela = false }
        Box(Modifier.fillMaxSize().background(Corrida.cores.fundo).statusBarsPadding().navigationBarsPadding()) {
            app.corridacerta.ui.telas.pro.TelaPro(dep, aoVoltar = { app.corridacerta.ui.telas.pro.PedidoPro.tela = false }, destaque = app.corridacerta.ui.telas.pro.PedidoPro.destaque)
        }
    }
}


