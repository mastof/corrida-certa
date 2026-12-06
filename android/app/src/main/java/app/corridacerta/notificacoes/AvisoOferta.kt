package app.corridacerta.notificacoes

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.toArgb
import app.corridacerta.R
import app.corridacerta.dados.AvaliacaoOferta
import app.corridacerta.dados.Oferta
import app.corridacerta.dados.Sinal
import app.corridacerta.util.reais
import java.util.Locale

/** Título e texto do aviso: "Essa corrida compensa" e a conta numa linha. */
fun textoDoAvisoDeOferta(o: Oferta, a: AvaliacaoOferta): Pair<String, String> {
    val titulo = when (a.sinal) {
        Sinal.Compensou -> "Essa corrida compensa"
        Sinal.Perto -> "Essa corrida deve ser avaliada"
        Sinal.NaoCompensou -> "Essa corrida não compensa"
    }
    val km = String.format(Locale.forLanguageTag("pt-BR"), "%.1f", o.kmTotal)
    val texto = buildList {
        add("${o.plataforma} · ${reais(o.valor)} · $km km")
        a.recebidoPorKm?.let { add("${reais(it)}/km") }
        a.sobra?.let { add("sobra ${reais(it)}") }
        a.sobraPorHora?.let { add("${reais(it).substringBefore(',')}/h") }
    }.joinToString(" · ")
    return titulo to texto
}

/**
 * Aviso do Android com o sinal da oferta, para quem está com o app fechado:
 * aparece no alto da tela (prioridade alta) e some sozinho em um minuto. A
 * mesma oferta não avisa duas vezes (a tela e o aviso da plataforma podem
 * mostrar a mesma corrida).
 */
object AvisoOferta {
    private const val CANAL = "sinal_oferta"
    private const val ID = 7301
    private var ultima: Triple<String, Double, Double>? = null
    private var ultimaEm = 0L

    private fun icone(c: Context, id: Int): android.graphics.Bitmap? =
        androidx.core.content.ContextCompat.getDrawable(c, id)?.toBitmap(128, 128)

    /** Parece aceita: ficou em "a conferir" (a pessoa confirma antes de entrar no extrato). */
    fun aConferir(contexto: Context, o: Oferta) = trocar(contexto, "Corrida aceita · confira no extrato", "${o.plataforma} · ${reais(o.valor)} · ficou em \"a conferir\"")

    private fun trocar(contexto: Context, titulo: String, texto: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val abrir = android.app.PendingIntent.getActivity(
            contexto, 2,
            android.content.Intent(contexto, app.corridacerta.MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP),
            android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(abrir)
            .setTimeoutAfter(10 * 60_000)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // checada acima
        NotificationManagerCompat.from(contexto).notify(ID, n)
    }

    fun avisar(contexto: Context, o: Oferta, a: AvaliacaoOferta) {
        val chave = Triple(o.plataforma, o.valor, o.kmViagem)
        val agora = System.currentTimeMillis()
        if (chave == ultima && agora - ultimaEm < 2 * 60_000) return
        ultima = chave
        ultimaEm = agora
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val gerente = contexto.getSystemService(NotificationManager::class.java)
        gerente.createNotificationChannel(NotificationChannel(CANAL, "Sinal da oferta", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Avisa se a oferta de corrida compensa pelo custo do seu veículo"
            setSound(null, null) // a plataforma já apita: o nosso aviso é silencioso
        })
        val (titulo, texto) = textoDoAvisoDeOferta(o, a)
        val cor = when (a.sinal) {
            Sinal.Compensou -> app.corridacerta.ui.tema.Sinal.compensa
            Sinal.Perto -> app.corridacerta.ui.tema.Sinal.avaliar
            Sinal.NaoCompensou -> app.corridacerta.ui.tema.Sinal.nao
        }.toArgb()
        val n = NotificationCompat.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setLargeIcon(icone(contexto, app.corridacerta.ui.telas.corridas.iconeDoSinal(a.sinal)))
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setColor(cor)
            .setColorized(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(60_000)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // checada acima
        NotificationManagerCompat.from(contexto).notify(ID, n)
    }
}
