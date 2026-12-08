package app.corridacerta

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import app.corridacerta.assinatura.Assinatura
import app.corridacerta.dados.ConferirPro
import app.corridacerta.dados.ContaRepositorio
import app.corridacerta.dados.CorridaApi
import app.corridacerta.dados.EnviarVeiculo
import app.corridacerta.dados.GuardaDetectadasPreferencias
import app.corridacerta.dados.GuardaTokenPreferencias
import app.corridacerta.dados.GuardaTurnosPreferencias
import app.corridacerta.dados.GuardaVeiculoPreferencias
import app.corridacerta.dados.GuardaVeiculoSincronizada
import app.corridacerta.dados.Localizacao
import app.corridacerta.dados.NominatimGeocodificador
import app.corridacerta.dados.Pro
import app.corridacerta.dados.RotasOsrm
import app.corridacerta.erros.RelatorioErros
import app.corridacerta.tela.Recentes
import app.corridacerta.ui.telas.combustivel.Dependencias

/**
 * Liga o relatório de erros antes de qualquer tela ou serviço (leitor da tela
 * e dos avisos) e guarda o que é do app inteiro: API, conta, assinatura da
 * Play, localização. Uma instância só, que não se perde ao girar o celular.
 */
class CorridaCertaApp : Application() {
    val api: CorridaApi by lazy { CorridaApi(BuildConfig.API_URL) }

    val conta: ContaRepositorio by lazy {
        ContaRepositorio(api, GuardaTokenPreferencias(this), aoLimparConta = { limparDadosDaConta(this) })
            .also { c -> api.aoRecusarToken = c::tokenRecusado }
    }

    val veiculos: GuardaVeiculoSincronizada by lazy {
        GuardaVeiculoSincronizada(GuardaVeiculoPreferencias(this), api, conta) { EnviarVeiculo.agendar(this) }
    }

    val assinatura: Assinatura by lazy { Assinatura(this, api, conta) }

    val dependencias: Dependencias by lazy {
        Dependencias(
            api, conta, Localizacao(this), veiculos, RotasOsrm(), GuardaDetectadasPreferencias(this),
            NominatimGeocodificador(), GuardaTurnosPreferencias(this), assinatura,
        )
    }

    override fun onCreate() {
        super.onCreate()
        RelatorioErros.iniciar(this)
        Pro.carregar(this)
        app.corridacerta.lembretes.agendarLembretes(this)
        ConferirPro.agendar(this)
        // a captura das telas saiu do app: apaga o que a versão de teste tinha guardado
        java.io.File(filesDir, "capturas.jsonl").delete()
        getSharedPreferences("leitor_tela", MODE_PRIVATE).edit { remove("captura") }
    }
}

fun Context.corridaCerta(): CorridaCertaApp = applicationContext as CorridaCertaApp

/**
 * Ao sair da conta (ou entrar com outra): apaga o que era dela neste celular.
 * Fica o veículo: é a configuração do carro do celular (ao criar conta ele vai
 * junto; ao entrar, o da conta substitui).
 */
private fun limparDadosDaConta(c: Context) {
    Pro.limpar(c)
    GuardaDetectadasPreferencias(c).salvar(emptyList())
    GuardaTurnosPreferencias(c).salvar(emptyList())
    Recentes.limpar(c)
    c.getSharedPreferences("leitor_tela", Context.MODE_PRIVATE).edit { remove("custo_km") }
    EnviarVeiculo.cancelar(c)
}
