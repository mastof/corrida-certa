package app.corridacerta.lembretes

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.corridacerta.MainActivity
import app.corridacerta.R
import app.corridacerta.dados.Custo
import app.corridacerta.dados.GuardaVeiculoPreferencias
import app.corridacerta.dados.Lembrete
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val CANAL = "manutencao"
private const val TRABALHO = "lembretes-manutencao"

/** Agenda a checagem diária (mantém o horário da que já existe e atualiza as condições). */
fun agendarLembretes(contexto: Context) {
    // uma vez por dia, e só com a bateria boa: o lembrete pode esperar algumas horas
    val pedido = PeriodicWorkRequestBuilder<LembretesWorker>(1, TimeUnit.DAYS)
        .setConstraints(androidx.work.Constraints.Builder().setRequiresBatteryNotLow(true).build())
        .build()
    WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(TRABALHO, ExistingPeriodicWorkPolicy.UPDATE, pedido)
}

/** Checa já (depois de salvar o veículo, um abastecimento ou liberar a notificação). */
fun verificarLembretesAgora(contexto: Context) {
    WorkManager.getInstance(contexto).enqueueUniqueWork("${TRABALHO}-agora", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<LembretesWorker>().build())
}

/** Fase do lembrete: avisa uma vez a 500 km e outra quando passa do prazo. */
internal fun fase(l: Lembrete): String? = when {
    l.faltamKm < 0 -> "vencido"
    l.faltamKm <= 500 -> "perto"
    else -> null
}

internal fun textoDoLembrete(l: Lembrete): String {
    val km = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.forLanguageTag("pt-BR")))
    return if (l.faltamKm < 0) "${l.nome}: passou cerca de ${km.format(-l.faltamKm)} km do prazo"
    else "${l.nome} em cerca de ${km.format(l.faltamKm)} km"
}

/**
 * Uma vez por dia: estima o hodômetro (última leitura + km por mês) e avisa
 * óleo, pneus e revisão perto do prazo. Cada fase de cada troca avisa uma vez só.
 */
class LembretesWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val v = GuardaVeiculoPreferencias(ctx).ler() ?: return Result.success()
        val lembretes = Custo.lembretes(v, Custo.hodometroProjetado(v, Instant.now()))
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val avisados = ctx.getSharedPreferences("lembretes", Context.MODE_PRIVATE)
        criarCanal(ctx)
        for (l in lembretes) {
            val f = fase(l) ?: continue
            val chave = "${l.nome}:${l.venceKm}:$f"
            if (avisados.getBoolean(chave, false)) continue
            notificar(ctx, l)
            avisados.edit { putBoolean(chave, true) }
        }
        return Result.success()
    }

    private fun criarCanal(ctx: Context) {
        val canal = NotificationChannel(CANAL, "Manutenção do veículo", NotificationManager.IMPORTANCE_DEFAULT)
        canal.description = "Óleo, pneus e revisão pela quilometragem estimada"
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    @android.annotation.SuppressLint("MissingPermission") // checada no doWork
    private fun notificar(ctx: Context, l: Lembrete) {
        val abrir = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(textoDoLembrete(l))
            .setContentText("Pela sua quilometragem estimada. Confira na aba Corridas.")
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(l.nome.hashCode(), n)
    }
}
