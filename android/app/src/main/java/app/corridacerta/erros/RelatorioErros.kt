package app.corridacerta.erros

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.corridacerta.BuildConfig
import app.corridacerta.corridaCerta
import app.corridacerta.dados.ErroApi
import app.corridacerta.dados.GuardaTokenPreferencias
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID

/** O que vai para o servidor (POST /v1/errors). */
@Serializable
data class Relatorio(
    val kind: String,
    val exception: String,
    val message: String? = null,
    val stack: String? = null,
    val screen: String? = null,
    val appVersion: String? = null,
    val android: String? = null,
    val device: String? = null,
    val happenedAt: String? = null,
    val context: Map<String, String>? = null,
)

/** Partes sem Android, testadas em RelatorioErrosTest. */
object Relatorios {
    fun de(t: Throwable, fatal: Boolean, tela: String?, contexto: Map<String, String>, agora: Instant): Relatorio = Relatorio(
        kind = if (fatal) "crash" else "erro",
        exception = t.javaClass.name,
        message = mensagem(t)?.take(2000),
        stack = pilha(t).take(16_000),
        screen = tela,
        appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})${if (BuildConfig.DEBUG) " debug" else if (BuildConfig.TESTE) " teste" else ""}",
        android = "Android ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})",
        device = listOfNotNull(Build.MANUFACTURER, Build.MODEL).joinToString(" ").ifBlank { null },
        happenedAt = agora.toString(),
        context = contexto.ifEmpty { null },
    )

    private val JSON_LIDO = Regex("""JSON input:.*""")
    private val EMAIL = Regex("""[\w.+-]+@[\w-]+(?:\.[\w-]+)+""")
    private val BEARER = Regex("""(?i)bearer\s+\S+""")
    /** Token do app ("id.vN.assinatura"), UUID, chave de compra: sequência longa com letras e números (nome de classe não tem número). */
    private val LONGO = Regex("""[A-Za-z0-9_\-+/=]{24,}""")

    /**
     * Mensagem que pode ir ao servidor: erro de JSON não leva mensagem (ela
     * repete a resposta do servidor); nas outras, corta o "JSON input:" e
     * esconde e-mails e tokens.
     */
    fun mensagem(t: Throwable): String? =
        if (t is kotlinx.serialization.SerializationException) null
        else t.message?.substringBefore("JSON input:")?.let(::limpar)?.trim()?.ifEmpty { null }

    /** A pilha começa com a mensagem: no erro de JSON ela sai inteira; nas outras, passa por [limpar]. */
    fun pilha(t: Throwable): String {
        val s = t.stackTraceToString()
        if (t !is kotlinx.serialization.SerializationException) return limpar(s)
        val i = s.indexOf("\n\tat ")
        return limpar(t.javaClass.name + if (i >= 0) s.substring(i) else "")
    }

    /** Tira dados da pessoa de um texto (mensagem ou pilha, que repete as mensagens). */
    fun limpar(texto: String): String {
        val semDados = EMAIL.replace(BEARER.replace(JSON_LIDO.replace(texto, "JSON input: •••"), "Bearer •••"), "•••@•••")
        return LONGO.replace(semDados) { m -> if (m.value.any(Char::isDigit) && m.value.any(Char::isLetter)) "•••" else m.value }
    }

    /** Mesmo tipo e mesmo ponto do código do app: um relatório por vez, não uma enxurrada. */
    fun chave(t: Throwable): String {
        val ponto = t.stackTrace.firstOrNull { it.className.startsWith("app.corridacerta") }
        return "${t.javaClass.name}@${ponto?.className}.${ponto?.methodName}"
    }

    /**
     * Erro de rede (sem internet, servidor fora) e recusa do servidor com
     * mensagem para a pessoa (4xx) não são defeito do app: não viram relatório.
     */
    fun valeRelatar(t: Throwable): Boolean = when (t) {
        is ErroApi -> t.status >= 500 // antes de IOException: ErroApi é um IOException
        is IOException -> false
        is kotlinx.coroutines.CancellationException -> false
        else -> true
    }
}

/**
 * Relatório de erro automático. Quando o app quebra (crash) ou acontece um erro
 * inesperado, guarda só o erro técnico: a pilha (sem e-mails nem tokens), a aba,
 * a versão e o aparelho. Sem print de tela. O envio é feito pelo WorkManager
 * quando há internet; o crash vai na próxima vez que o app abrir.
 */
// guarda só o applicationContext, que vive o app inteiro: não vaza
@android.annotation.SuppressLint("StaticFieldLeak")
object RelatorioErros {
    private const val PASTA = "erros"
    private const val MAXIMO_PENDENTES = 20
    private val json = Json { encodeDefaults = false; explicitNulls = false; ignoreUnknownKeys = true }

    private lateinit var app: Context
    /** Aba ou tela aberta agora (MainActivity atualiza). */
    @Volatile var tela: String? = null
    private val recentes = mutableMapOf<String, Long>()

    fun iniciar(application: Application) {
        app = application.applicationContext
        // versões antigas tinham a opção de mandar print: some a preferência que sobrou
        app.getSharedPreferences("erros", Context.MODE_PRIVATE).edit { remove("print") }
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, erro ->
            runCatching { registrar(erro, fatal = true, enviarJa = false) }
            anterior?.uncaughtException(thread, erro)
        }
        enviarPendentes(app)
    }

    /**
     * Registra um erro. Pode chamar de qualquer thread. Não registra erro de
     * rede nem o mesmo erro duas vezes em 10 minutos.
     */
    fun registrar(t: Throwable, fatal: Boolean = false, contexto: Map<String, String> = emptyMap(), enviarJa: Boolean = true) {
        if (!::app.isInitialized) return
        if (!fatal && !Relatorios.valeRelatar(t)) return
        val agora = System.currentTimeMillis()
        val chave = Relatorios.chave(t)
        synchronized(recentes) {
            if (!fatal && (recentes[chave] ?: 0) > agora - 10 * 60_000) return
            recentes[chave] = agora
        }
        val r = Relatorios.de(t, fatal, tela, contexto, Instant.ofEpochMilli(agora))
        guardar(r)
        if (enviarJa) enviarPendentes(app)
    }

    private fun pasta(c: Context) = File(c.filesDir, PASTA).apply { mkdirs() }

    private fun guardar(r: Relatorio) {
        val dir = pasta(app)
        File(dir, "${System.currentTimeMillis()}-${UUID.randomUUID()}.json").writeText(json.encodeToString(Relatorio.serializer(), r))
        dir.listFiles()?.sortedBy { it.name }?.dropLast(MAXIMO_PENDENTES)?.forEach { it.delete() }
    }

    fun enviarPendentes(c: Context) {
        if (pasta(c).listFiles().isNullOrEmpty()) return
        WorkManager.getInstance(c).enqueueUniqueWork(
            "enviar_erros",
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<EnviarErros>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }

    /** Manda cada relatório guardado; apaga o que o servidor recebeu (ou recusou de vez). */
    class EnviarErros(contexto: Context, params: WorkerParameters) : CoroutineWorker(contexto, params) {
        override suspend fun doWork(): Result {
            // a API do app (o mesmo cliente HTTP); token só se houver, sem criar conta
            val api = applicationContext.corridaCerta().api
            val token = GuardaTokenPreferencias(applicationContext).ler()
            var tentarDeNovo = false
            for (f in pasta(applicationContext).listFiles().orEmpty().sortedBy { it.name }) {
                try {
                    api.enviarErro(token, f.readText())
                    f.delete()
                } catch (e: ErroApi) {
                    if (e.status == 429 || e.status >= 500) tentarDeNovo = true else f.delete() // 4xx: não adianta mandar de novo
                } catch (_: IOException) {
                    tentarDeNovo = true
                }
            }
            return if (tentarDeNovo) Result.retry() else Result.success()
        }
    }
}
