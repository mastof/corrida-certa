package app.corridacerta.assinatura

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import app.corridacerta.dados.CorridaApi
import app.corridacerta.dados.ContaRepositorio
import app.corridacerta.dados.Planos
import app.corridacerta.dados.Pro
import app.corridacerta.dados.meuId
import app.corridacerta.ui.telas.combustivel.mensagemDeErro
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest

/** Um plano como a Play Store mostra: preço já formatado na moeda da pessoa. */
data class OfertaPlano(
    val plano: String,
    val preco: String,
    val comTeste: Boolean,
    internal val detalhes: ProductDetails,
    internal val tokenOferta: String,
)

sealed interface ResultadoCompra {
    data object Feita : ResultadoCompra
    data object Cancelada : ResultadoCompra
    data object Pendente : ResultadoCompra
    data class Erro(val mensagem: String) : ResultadoCompra
}

/**
 * Assinatura do Pro pela Google Play Billing. Compra na Play, manda o token
 * para o servidor (que confere com a Google, reconhece e libera o Pro) e
 * atualiza o Pro no app. Sem Play Store (emulador sem Google Play, app
 * instalado de fora), [ofertas] volta vazio e a tela explica.
 *
 * Uma instância só no app (CorridaCertaApp): uma conexão com a Play, que não
 * se perde ao girar o celular. O resultado da compra chega na thread principal.
 */
class Assinatura(contexto: Context, private val api: CorridaApi, private val conta: ContaRepositorio) {
    private val app = contexto.applicationContext
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var aoTerminar: ((ResultadoCompra) -> Unit)? = null
    /** Uma conexão por vez: duas telas pedindo juntas esperam a mesma. */
    private val conectando = Mutex()
    /** Id da conta embaralhado (SHA-256): a Play liga a compra à conta sem saber quem é. */
    @Volatile private var contaOfuscada: String? = null

    private val cliente: BillingClient = BillingClient.newBuilder(app)
        .setListener { r, compras -> escopo.launch { tratar(r, compras) } }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private suspend fun conectar(): Boolean = conectando.withLock {
        if (cliente.isReady) return@withLock true
        val pronto = CompletableDeferred<Boolean>()
        cliente.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) { pronto.complete(r.responseCode == BillingClient.BillingResponseCode.OK) }
            override fun onBillingServiceDisconnected() { pronto.complete(false) }
        })
        withTimeoutOrNull(8_000) { pronto.await() } ?: false
    }

    /** Planos com o preço da Play (mensal e anual). Vazio = Play indisponível ou produto não criado no Play Console. */
    suspend fun ofertas(): List<OfertaPlano> {
        // de novo a cada vez: a conta pode ter mudado (saiu e entrou com outra)
        contaOfuscada = runCatching { sha256(conta.meuId()) }.getOrNull()
        if (!conectar()) return emptyList()
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(Planos.PRODUTO).setProductType(BillingClient.ProductType.SUBS).build(),
        )).build()
        val r = cliente.queryProductDetails(params)
        val produto = r.productDetailsList?.firstOrNull() ?: return emptyList()
        val ofertas = produto.subscriptionOfferDetails.orEmpty()
        return listOf("mensal", "anual").mapNotNull { plano ->
            val doPlano = ofertas.filter { it.basePlanId == plano }
            // a oferta com teste grátis vem primeiro; quem já testou só recebe o plano base
            val escolhida = doPlano.firstOrNull { it.offerId == Planos.OFERTA_TESTE } ?: doPlano.firstOrNull { it.offerId == null } ?: doPlano.firstOrNull()
                ?: return@mapNotNull null
            val pago = escolhida.pricingPhases.pricingPhaseList.lastOrNull() ?: return@mapNotNull null
            OfertaPlano(plano, pago.formattedPrice, escolhida.offerId == Planos.OFERTA_TESTE, produto, escolhida.offerToken)
        }
    }

    /** Abre a compra na Play. [terminou] é chamado na thread principal. */
    fun comprar(atividade: Activity, oferta: OfertaPlano, terminou: (ResultadoCompra) -> Unit) {
        aoTerminar = terminou
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(oferta.detalhes).setOfferToken(oferta.tokenOferta).build(),
        )).apply { contaOfuscada?.let { setObfuscatedAccountId(it) } }.build()
        val r = cliente.launchBillingFlow(atividade, params)
        when (r.responseCode) {
            BillingClient.BillingResponseCode.OK -> Unit // o resultado chega no listener
            // já assina (outro celular, compra que não chegou ao servidor): manda de novo e libera
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> escopo.launch { avisar(jaAssina()) }
            else -> {
                aoTerminar = null
                terminou(ResultadoCompra.Erro("A Play Store não abriu a compra (${r.debugMessage.ifBlank { r.responseCode.toString() }})."))
            }
        }
    }

    private suspend fun tratar(r: BillingResult, compras: List<Purchase>?) {
        val resultado = when (r.responseCode) {
            BillingClient.BillingResponseCode.USER_CANCELED -> ResultadoCompra.Cancelada
            BillingClient.BillingResponseCode.OK ->
                compras.orEmpty().map { enviar(it) }.firstOrNull() ?: ResultadoCompra.Erro("A compra não voltou da Play Store.")
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> jaAssina()
            else -> ResultadoCompra.Erro("A Play Store recusou a compra (${r.debugMessage.ifBlank { r.responseCode.toString() }}).")
        }
        avisar(resultado)
    }

    /** Entrega o resultado uma vez só, na thread principal. */
    private suspend fun avisar(resultado: ResultadoCompra) {
        val f = aoTerminar ?: return
        aoTerminar = null
        withContext(Dispatchers.Main) { f(resultado) }
    }

    /** A Play diz que a pessoa já assina: manda as compras ao servidor e responde pelo Pro que voltou. */
    private suspend fun jaAssina(): ResultadoCompra {
        val resultados = sincronizarAgora()
        return when {
            Pro.ativoEm(Pro.estado.value, java.time.Instant.now()) -> ResultadoCompra.Feita
            resultados.any { it is ResultadoCompra.Erro } -> resultados.first { it is ResultadoCompra.Erro }
            else -> ResultadoCompra.Pendente // a Play ainda não confirmou (boleto, Pix) ou o servidor confere depois
        }
    }

    /** Manda a compra para o servidor conferir. Pendente (boleto, Pix) espera a Play confirmar. */
    private suspend fun enviar(p: Purchase): ResultadoCompra {
        if (p.purchaseState == Purchase.PurchaseState.PENDING) return ResultadoCompra.Pendente
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) return ResultadoCompra.Erro("Compra não concluída.")
        return try {
            Pro.atualizar(app, api.registrarCompraPlay(conta.garantirToken(), Planos.PRODUTO, p.purchaseToken))
            ResultadoCompra.Feita
        } catch (e: Exception) {
            // o servidor vai conferir de novo na próxima abertura (sincronizar)
            ResultadoCompra.Erro(mensagemDeErro(e))
        }
    }

    private suspend fun sincronizarAgora(): List<ResultadoCompra> {
        if (!conectar()) return emptyList()
        val r = cliente.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build())
        return r.purchasesList.map { enviar(it) }
    }

    /** Ao abrir o app: manda de novo as assinaturas que a Play conhece (renovação, outro celular, compra que não chegou). */
    fun sincronizar() {
        escopo.launch { sincronizarAgora() }
    }

    private fun sha256(texto: String): String =
        MessageDigest.getInstance("SHA-256").digest(texto.toByteArray()).joinToString("") { "%02x".format(it) }
}
