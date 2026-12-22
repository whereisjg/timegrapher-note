package app.tgnote.timegrapher;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;

/**
 * "Pro" subscription through Google Play Billing (Play Billing Library 8).
 * Play Console: subscription product pro_sub with base plans "monthly" and "yearly" (a free-trial offer on either is
 * picked up automatically). Pro is on while Play reports an active subscription; when it lapses Play stops returning
 * it and pro turns off. The flag is cached so the app works offline, and re-checked against Play on every resume.
 */
public class Billing implements PurchasesUpdatedListener {
    static final String PRODUCT_ID = "pro_sub";

    /** The state, the prices or a purchase changed (on any thread). note = Korean source text to show, or null; {0} in it stands for code. */
    interface Listener { void changed(String note, int code); }

    private final Listener listener;
    private final SharedPreferences prefs;
    private final BillingClient client;
    private volatile ProductDetails details;
    // pro is open without buying for builds run from Android Studio (debuggable) and for closed-test bundles built with
    // proFreeTesting=true (resource pro_free); a normal release bundle is neither
    private final boolean debug;

    Billing(Context c, Listener listener) {
        this.listener = listener;
        this.prefs = c.getSharedPreferences("billing", 0);
        this.debug = (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0 || c.getResources().getBoolean(R.bool.pro_free);
        this.client = BillingClient.newBuilder(c)
                .setListener(this)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build();
        connect();
    }

    private void connect() {
        client.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult r) {
                if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    queryDetails();
                    queryOwned();
                }
            }

            @Override
            public void onBillingServiceDisconnected() {
                // auto reconnection is enabled
            }
        });
    }

    // ---- called from the app (main thread) ----

    boolean isPro() {
        return debug || prefs.getBoolean("pro", false);
    }

    /** an actual Play subscription (pro can also be open without one in test builds) */
    boolean subscribed() {
        return prefs.getBoolean("pro", false);
    }

    /**
     * {"monthly":"₩2,900","yearly":"₩24,900","monthlyMicros":2900000000,"yearlyMicros":24900000000,"currency":"KRW","trial":7}
     * — prices as Play formats them for this user's country, kept for the next start
     */
    String prices() {
        return prefs.getString("prices", "{}");
    }

    /** asks Play again; connects first when that failed before (Play was being updated, for instance) */
    void refresh() {
        if (client.isReady()) {
            queryOwned();
            if (details == null) queryDetails();
        } else if (client.getConnectionState() == BillingClient.ConnectionState.DISCONNECTED) connect();
    }

    /** plan: "monthly" or "yearly" (the base plan id in Play Console) */
    void buyPlan(Activity act, String plan) {
        String token = details == null ? null : offerToken(details, plan);
        if (!client.isReady() || token == null) {
            listener.changed("구글 플레이 결제에 연결하지 못했습니다. 인터넷 연결을 확인하고 잠시 후 다시 눌러 주세요.", 0);
            refresh();
            return;
        }
        BillingFlowParams.ProductDetailsParams pdp = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .setOfferToken(token)
                .build();
        BillingFlowParams params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(Collections.singletonList(pdp))
                .build();
        int code = client.launchBillingFlow(act, params).getResponseCode();
        if (code == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) queryOwned();
        else if (code != BillingClient.BillingResponseCode.OK) listener.changed("결제 창을 열지 못했습니다. ({0})", code);
    }

    // ---- Play callbacks ----

    @Override
    public void onPurchasesUpdated(BillingResult r, List<Purchase> purchases) {
        int code = r.getResponseCode();
        if (code == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (Purchase p : purchases) handle(p, true);
        } else if (code == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            queryOwned();
        } else if (code != BillingClient.BillingResponseCode.USER_CANCELED) {
            listener.changed("결제가 완료되지 않았습니다. ({0})", code);
        }
    }

    private void queryDetails() {
        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
                .setProductList(Collections.singletonList(
                        QueryProductDetailsParams.Product.newBuilder()
                                .setProductId(PRODUCT_ID)
                                .setProductType(BillingClient.ProductType.SUBS)
                                .build()))
                .build();
        client.queryProductDetailsAsync(params, (r, result) -> {
            if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) return;
            List<ProductDetails> list = result.getProductDetailsList();
            if (list == null || list.isEmpty()) return;
            details = list.get(0);
            try {
                JSONObject o = new JSONObject();
                int trial = 0;
                List<ProductDetails.SubscriptionOfferDetails> offers = details.getSubscriptionOfferDetails();
                if (offers != null) for (ProductDetails.SubscriptionOfferDetails od : offers) {
                    List<ProductDetails.PricingPhase> ph = od.getPricingPhases().getPricingPhaseList();
                    if (ph.isEmpty()) continue;
                    // the last phase is the regular price; a free first phase is the trial (P7D → 7 days)
                    ProductDetails.PricingPhase last = ph.get(ph.size() - 1);
                    if (od.getOfferId() == null) {
                        o.put(od.getBasePlanId(), last.getFormattedPrice());
                        o.put(od.getBasePlanId() + "Micros", last.getPriceAmountMicros());
                        o.put("currency", last.getPriceCurrencyCode());
                    }
                    ProductDetails.PricingPhase first = ph.get(0);
                    if (ph.size() > 1 && first.getPriceAmountMicros() == 0) trial = Math.max(trial, days(first.getBillingPeriod()));
                }
                o.put("trial", trial);
                prefs.edit().putString("prices", o.toString()).apply();
            } catch (Exception ignored) {
            }
            listener.changed(null, 0);
        });
    }

    /** the trial offer of the base plan if there is one the user can still take, else the plain base plan */
    private static String offerToken(ProductDetails d, String plan) {
        List<ProductDetails.SubscriptionOfferDetails> offers = d.getSubscriptionOfferDetails();
        if (offers == null) return null;
        String base = null, trial = null;
        for (ProductDetails.SubscriptionOfferDetails od : offers) {
            if (!plan.equals(od.getBasePlanId())) continue;
            if (od.getOfferId() == null) base = od.getOfferToken(); else if (trial == null) trial = od.getOfferToken();
        }
        return trial != null ? trial : base;
    }

    /** ISO-8601 period such as P7D, P1W, P1M → days */
    private static int days(String p) {
        try {
            int n = Integer.parseInt(p.replaceAll("[^0-9]", ""));
            if (p.endsWith("D")) return n;
            if (p.endsWith("W")) return n * 7;
            if (p.endsWith("M")) return n * 30;
        } catch (Exception ignored) {
        }
        return 0;
    }

    private void queryOwned() {
        QueryPurchasesParams params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build();
        client.queryPurchasesAsync(params, (r, purchases) -> {
            if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) return; // offline: keep the cached flag
            boolean owned = false;
            for (Purchase p : purchases) {
                if (p.getProducts().contains(PRODUCT_ID) && p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
                    owned = true;
                    acknowledge(p);
                }
            }
            setPro(owned, null);
        });
    }

    private void handle(Purchase p, boolean fresh) {
        if (!p.getProducts().contains(PRODUCT_ID)) return;
        if (p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
            acknowledge(p);
            setPro(true, fresh ? "프로 구독이 시작되었습니다. 고맙습니다!" : null);
        } else if (p.getPurchaseState() == Purchase.PurchaseState.PENDING) {
            listener.changed("결제가 승인 대기 중입니다. 완료되면 프로가 자동으로 켜집니다.", 0);
        }
    }

    private void acknowledge(Purchase p) {
        if (p.isAcknowledged()) return;
        AcknowledgePurchaseParams ap = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(p.getPurchaseToken())
                .build();
        client.acknowledgePurchase(ap, r -> { });
    }

    private void setPro(boolean v, String note) {
        prefs.edit().putBoolean("pro", v).apply();
        listener.changed(note, 0);
    }
}
