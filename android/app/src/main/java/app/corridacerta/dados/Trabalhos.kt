package app.corridacerta.dados

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.corridacerta.corridaCerta
import java.io.IOException
import java.util.concurrent.TimeUnit

/*
 * Trabalhos em segundo plano (WorkManager): sobrevivem a girar o celular,
 * fechar o app e ficar sem internet; tentam de novo com espera crescente.
 */

private val comInternet = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

/** Erro que vale tentar de novo: rede, limite de pedidos ou servidor fora. */
private fun tentarDeNovo(e: IOException): Boolean = e !is ErroApi || e.status == 429 || e.status >= 500

/**
 * Confere o Pro no servidor a cada 12 h (com internet), mesmo sem abrir o app:
 * o leitor da tela e o dos avisos não param para quem paga. Sem internet,
 * vale a regra dos 7 dias de [Pro.ativo].
 */
class ConferirPro(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
    override suspend fun doWork(): Result {
        val conta = applicationContext.corridaCerta().conta
        if (!conta.temConta) return Result.success()
        return try {
            conta.perfil().pro?.let { Pro.atualizar(applicationContext, it) }
            Result.success()
        } catch (e: IOException) {
            if (tentarDeNovo(e)) Result.retry() else Result.success() // sessão expirada: espera a pessoa entrar
        }
    }

    companion object {
        private const val NOME = "conferir-pro"

        /** Mantém o horário do que já está agendado. */
        fun agendar(c: Context) {
            val pedido = PeriodicWorkRequestBuilder<ConferirPro>(12, TimeUnit.HOURS)
                .setConstraints(comInternet)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.UPDATE, pedido)
        }
    }
}

/**
 * Manda o veículo para a conta. Agendado a cada mudança (o último pedido
 * substitui o anterior, então espera a pessoa parar de digitar); sem
 * internet, vai quando ela voltar.
 */
class EnviarVeiculo(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.corridaCerta()
        if (!app.conta.temConta) return Result.success()
        val v = GuardaVeiculoPreferencias(applicationContext).ler() ?: return Result.success()
        return try {
            app.api.salvarVeiculo(app.conta.garantirToken(), veiculoParaJson(v))
            Result.success()
        } catch (e: IOException) {
            if (tentarDeNovo(e)) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val NOME = "enviar-veiculo"

        fun agendar(c: Context) {
            val pedido = OneTimeWorkRequestBuilder<EnviarVeiculo>()
                .setInitialDelay(1500, TimeUnit.MILLISECONDS)
                .setConstraints(comInternet)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(c).enqueueUniqueWork(NOME, ExistingWorkPolicy.REPLACE, pedido)
        }

        fun cancelar(c: Context) {
            WorkManager.getInstance(c).cancelUniqueWork(NOME)
        }
    }
}
