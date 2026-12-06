package app.corridacerta.dados

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Um cliente HTTP só no app inteiro (telas, leitores e workers): as conexões
 * e as threads do OkHttp são compartilhadas. Quem precisa de outro tempo
 * limite usa `Rede.http.newBuilder()`, que reaproveita o mesmo pool.
 */
object Rede {
    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
