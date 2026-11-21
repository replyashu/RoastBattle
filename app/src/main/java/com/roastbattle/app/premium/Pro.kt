package com.roastbattle.app.premium

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.roastbattle.app.BuildConfig
import com.roastbattle.app.telemetry.Telemetry
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Roast Battle Pro: one subscription ("roast_pro") with two auto-renewing base plans, "monthly" and "yearly".
 * Create exactly these ids in Play Console > Monetize > Subscriptions. Pro = unlimited battles and no ads.
 * Play Billing 9 on the phone, no server; the result is cached so Pro works offline.
 */
object Pro : PurchasesUpdatedListener {
    private const val TAG = "RoastPro"
    const val PRODUCT = "roast_pro"
    const val MONTHLY = "monthly"
    const val YEARLY = "yearly"
    private const val PREFS = "roastbattle_pro"

    /** A price on a buy button. */
    data class Plan(val basePlanId: String, val price: String, internal val details: ProductDetails, internal val offerToken: String)

    enum class Outcome { COMPLETED, PENDING, CANCELLED, FAILED }

    private var client: BillingClient? = null
    private var prefs: android.content.SharedPreferences? = null

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()
    val isPro: Boolean get() = _active.value

    private val _plans = MutableStateFlow<Map<String, Plan>>(emptyMap())
    /** Loaded prices by base plan id; empty until Play answers (or if the subscription isn't set up yet). */
    val plans: StateFlow<Map<String, Plan>> = _plans.asStateFlow()

    private val _outcomes = MutableSharedFlow<Outcome>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val outcomes: SharedFlow<Outcome> = _outcomes.asSharedFlow()

    fun init(context: Context) {
        if (client != null) return
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { _active.value = it.getBoolean("active", false) }
        client = BillingClient.newBuilder(context.applicationContext)
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
        connect()
    }

    private fun connect() {
        val c = client ?: return
        if (c.isReady) {
            onReady()
            return
        }
        runCatching {
            c.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingResponseCode.OK) onReady()
                    else Log.w(TAG, "Billing setup: ${result.responseCode} ${result.debugMessage}")
                }

                override fun onBillingServiceDisconnected() = Unit
            })
        }.onFailure { Log.w(TAG, "startConnection failed", it) }
    }

    private fun onReady() {
        loadPlans()
        refresh()
    }

    /** Call when the app comes to the foreground: picks up renewals, expiries and purchases made elsewhere. */
    fun refresh(onDone: ((Boolean) -> Unit)? = null) {
        val c = client ?: run {
            onDone?.invoke(false)
            return
        }
        if (!c.isReady) {
            connect()
            onDone?.invoke(false)
            return
        }
        if (_plans.value.isEmpty()) loadPlans()
        c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.SUBS).build()) { result, purchases ->
            if (result.responseCode == BillingResponseCode.OK) {
                grant(purchases, authoritative = true)
                onDone?.invoke(isPro)
            } else {
                onDone?.invoke(false)
            }
        }
    }

    private fun loadPlans() {
        val c = client ?: return
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(ProductType.SUBS).build()))
            .build()
        c.queryProductDetailsAsync(params) { result, details ->
            if (result.responseCode != BillingResponseCode.OK) {
                Log.w(TAG, "Product details: ${result.responseCode} ${result.debugMessage}")
                return@queryProductDetailsAsync
            }
            val plans = details.productDetailsList.flatMap { d ->
                d.subscriptionOfferDetails.orEmpty()
                    .filter { it.offerId == null } // the base plans themselves, not promo offers
                    .mapNotNull { o ->
                        val phase = o.pricingPhases.pricingPhaseList.lastOrNull() ?: return@mapNotNull null
                        Plan(o.basePlanId, phase.formattedPrice, d, o.offerToken)
                    }
            }
            _plans.value = plans.associateBy { it.basePlanId }
        }
    }

    /** Opens Google Play's purchase sheet for a base plan. False if prices aren't loaded or Play refused. */
    fun buy(activity: Activity, basePlanId: String): Boolean {
        val c = client ?: return false
        val plan = _plans.value[basePlanId] ?: run {
            loadPlans()
            return false
        }
        val product = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(plan.details)
            .setOfferToken(plan.offerToken)
            .build()
        Telemetry.event("purchase_started", "product" to "$PRODUCT/$basePlanId")
        val result = c.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(product)).build())
        return result.responseCode == BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                if (list.any { it.purchaseState == Purchase.PurchaseState.PENDING }) _outcomes.tryEmit(Outcome.PENDING)
                grant(list, authoritative = false)
                if (list.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }) {
                    _outcomes.tryEmit(Outcome.COMPLETED)
                    Telemetry.event("purchase_completed", "product" to PRODUCT)
                }
            }
            BillingResponseCode.USER_CANCELED -> _outcomes.tryEmit(Outcome.CANCELLED)
            BillingResponseCode.ITEM_ALREADY_OWNED -> {
                refresh()
                _outcomes.tryEmit(Outcome.COMPLETED)
            }
            else -> {
                Log.w(TAG, "Purchase failed: ${result.responseCode} ${result.debugMessage}")
                _outcomes.tryEmit(Outcome.FAILED)
            }
        }
    }

    private fun grant(purchases: List<Purchase>, authoritative: Boolean) {
        val owned = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && PRODUCT in it.products && verify(it) }
        val now = owned.isNotEmpty()
        setActive(if (authoritative) now else isPro || now)
        // Unacknowledged purchases are refunded by Play after 3 days.
        owned.filter { !it.isAcknowledged }.forEach { p ->
            client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { r ->
                if (r.responseCode != BillingResponseCode.OK) Log.w(TAG, "Acknowledge failed: ${r.responseCode}")
            }
        }
    }

    private fun setActive(value: Boolean) {
        _active.value = value
        prefs?.edit()?.putBoolean("active", value)?.apply()
    }

    /** With roastbattle.playLicenseKey set, checks Play's signature on the purchase; otherwise trusts Play. */
    private fun verify(purchase: Purchase): Boolean {
        val key = BuildConfig.PLAY_LICENSE_KEY
        if (key.isBlank()) return true
        return runCatching {
            val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getMimeDecoder().decode(key)))
            Signature.getInstance("SHA1withRSA").run {
                initVerify(pub)
                update(purchase.originalJson.toByteArray())
                verify(Base64.getMimeDecoder().decode(purchase.signature))
            }
        }.getOrElse {
            Log.w(TAG, "Signature check failed", it)
            false
        }
    }
}
