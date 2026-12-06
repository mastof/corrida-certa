package app.corridacerta.dados

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import androidx.core.util.Consumer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Localização pelo serviço do próprio Android (sem Google Play Services),
 * para o app continuar 100% open source. Usada para listar postos perto e
 * para o backend conferir que a pessoa está no posto ao informar ou votar.
 */
class Localizacao(contexto: Context) {
    private val contexto = contexto.applicationContext
    private val gerente = this.contexto.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    /** A resposta só retoma a corrotina: a thread principal basta (nenhuma thread própria para vazar). */
    private val executor = ContextCompat.getMainExecutor(this.contexto)

    fun temPermissao(): Boolean =
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Posição atual; usa a última conhecida (até 2 min) se o GPS demorar. */
    @SuppressLint("MissingPermission")
    suspend fun atual(): Ponto? {
        if (!temPermissao()) return null
        val provedores = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter(gerente::isProviderEnabled)
        val recente = provedores.mapNotNull { gerente.getLastKnownLocation(it) }
            .filter { System.currentTimeMillis() - it.time < 120_000 }
            .maxByOrNull { it.time }
        for (p in provedores) {
            val loc = withTimeoutOrNull(8_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    // passou do tempo (ou a tela fechou): cancela o pedido ao GPS, que senão segue ligado
                    val sinal = CancellationSignal()
                    cont.invokeOnCancellation { sinal.cancel() }
                    LocationManagerCompat.getCurrentLocation(gerente, p, sinal, executor, Consumer<Location?> { if (cont.isActive) cont.resume(it) })
                }
            }
            if (loc != null) return Ponto(loc.latitude, loc.longitude)
        }
        return recente?.let { Ponto(it.latitude, it.longitude) }
    }
}
