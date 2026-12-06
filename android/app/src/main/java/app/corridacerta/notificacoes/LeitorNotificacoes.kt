package app.corridacerta.notificacoes

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.corridacerta.BuildConfig
import app.corridacerta.MainActivity
import app.corridacerta.R
import app.corridacerta.dados.Detectada
import app.corridacerta.dados.GuardaDetectadasPreferencias
import app.corridacerta.dados.GuardaVeiculoPreferencias
import app.corridacerta.dados.Custo
import app.corridacerta.dados.LeitorCorridas
import app.corridacerta.dados.LeitorOfertas
import app.corridacerta.dados.Veiculo
import app.corridacerta.dados.paraExtrato
import app.corridacerta.dados.PLATAFORMAS_POR_PACOTE
import java.time.Instant
import java.util.UUID

/** No app de debug, avisos postados pelo adb (`cmd notification post`) servem de teste. */
const val PACOTE_TESTE = "com.android.shell"

/**
 * Recebe os avisos do Android, mas só olha os dos apps que a pessoa escolheu
 * (Perfil › Configuração › Registro de corridas). Corrida concluída lida vai
 * para "a conferir" no extrato; nada é enviado sem a pessoa confirmar.
 */
class LeitorNotificacoes : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try { processar(sbn) } catch (t: Throwable) { app.corridacerta.erros.RelatorioErros.registrar(t, contexto = mapOf("onde" to "leitor_notificacoes", "pacote" to sbn.packageName)) }
    }

    private fun processar(sbn: StatusBarNotification) {
        // corridas pelos avisos são do Pro
        if (!app.corridacerta.dados.Pro.ativo(applicationContext)) return
        val pacote = sbn.packageName
        if (pacote == packageName) return
        val escolhidos = GuardaVeiculoPreferencias(applicationContext).ler()?.appsNotificacao.orEmpty()
        val permitido = pacote in escolhidos || (app.corridacerta.util.ModoTeste.ligado && pacote == PACOTE_TESTE)
        if (!permitido) return

        val extras = sbn.notification.extras
        val titulo = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val texto = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()
        val nome = nomeDaPlataforma(this, pacote)
        // oferta que chegou pelo aviso da plataforma ("Nova viagem · R$ 18,40 · 6,3 km"): avisa o sinal
        LeitorOfertas.ler(nome, listOfNotNull(titulo, texto))?.let { oferta ->
            val v = GuardaVeiculoPreferencias(applicationContext).ler() ?: Veiculo()
            val custoKm = Custo.paraExtrato(v, null) ?: app.corridacerta.tela.ultimoCustoKm(this)
            AvisoOferta.avisar(this, oferta, LeitorOfertas.avaliar(oferta, custoKm, v.minimoPorKm))
            return
        }
        val d = LeitorCorridas.ler(pacote, nome, titulo, texto, Instant.ofEpochMilli(sbn.postTime), UUID.randomUUID().toString(), chave = sbn.key) ?: return
        if (app.corridacerta.tela.Recentes.jaRegistrada(applicationContext, pacote, d.valor, sbn.key)) return // já entrou pela leitura da tela
        if (GuardaDetectadasPreferencias(applicationContext).adicionar(d)) avisar(d)
    }

    private fun avisar(d: Detectada) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val gerente = getSystemService(NotificationManager::class.java)
        gerente.createNotificationChannel(NotificationChannel(CANAL, "Corridas lidas", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Corridas lidas dos avisos das plataformas, para conferir"
        })
        val abrir = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val valor = "R$ " + "%.2f".format(java.util.Locale.forLanguageTag("pt-BR"), d.valor)
        val n = NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Corrida de $valor lida · ${d.plataforma}")
            .setContentText(if (d.km == null) "Falta o km: confira no extrato" else "Confira no extrato para entrar")
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // checada acima
        NotificationManagerCompat.from(this).notify(d.id.hashCode(), n)
    }

    companion object {
        private const val CANAL = "corridas_lidas"
    }
}

/** Nome mostrado: o conhecido, senão o rótulo que o Android dá ao app. */
fun nomeDaPlataforma(contexto: Context, pacote: String): String =
    PLATAFORMAS_POR_PACOTE[pacote]
        ?: if (pacote == PACOTE_TESTE) "Teste"
        else runCatching { contexto.packageManager.getApplicationLabel(contexto.packageManager.getApplicationInfo(pacote, 0)).toString() }.getOrDefault(pacote)

/** A permissão de acesso às notificações está ligada para este app? */
fun leituraLigada(contexto: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(contexto).contains(contexto.packageName)
