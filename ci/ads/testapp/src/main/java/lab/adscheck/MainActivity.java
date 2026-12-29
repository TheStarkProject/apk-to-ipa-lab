package lab.adscheck;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import com.google.android.gms.ads.*;
import com.google.android.gms.ads.initialization.InitializationStatus;
import com.google.android.gms.ads.initialization.OnInitializationCompleteListener;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.gms.ads.nativead.MediaView;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdOptions;
import com.google.android.gms.ads.nativead.NativeAdView;
import android.widget.Button;
import android.widget.ImageView;
import com.google.android.gms.ads.rewarded.RewardItem;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.FormError;
import com.google.android.ump.UserMessagingPlatform;

/** Google's ads with Google's Android test ad units: a banner, an interstitial, a rewarded ad, a native ad, the consent check */
public class MainActivity extends Activity {
    static final String INTER = "ca-app-pub-3940256099942544/1033173712", REWARD = "ca-app-pub-3940256099942544/5224354917",
        NATIVE = "ca-app-pub-3940256099942544/2247696110";
    TextView status, coinsView; InterstitialAd inter; RewardedAd rewarded; NativeAd nativeAd; int coins;

    void say(String s) { Log.i("adscheck", s); status.setText(s); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.main);
        status = findViewById(R.id.status); coinsView = findViewById(R.id.coins);
        final ConsentInformation ci = UserMessagingPlatform.getConsentInformation(this);
        ci.requestConsentInfoUpdate(this, new ConsentRequestParameters.Builder().build(),
            new ConsentInformation.OnConsentInfoUpdateSuccessListener() { public void onConsentInfoUpdateSuccess() {
                Log.i("adscheck", "consent status " + ci.getConsentStatus() + ", can request ads " + ci.canRequestAds());
                start();
            } },
            new ConsentInformation.OnConsentInfoUpdateFailureListener() { public void onConsentInfoUpdateFailure(FormError e) {
                Log.i("adscheck", "consent check failed: " + e.getMessage()); start();
            } });
        findViewById(R.id.inter).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (inter == null) { say("Interstitial not ready"); return; }
            inter.setFullScreenContentCallback(new FullScreenContentCallback() {
                @Override public void onAdShowedFullScreenContent() { Log.i("adscheck", "interstitial showing"); }
                @Override public void onAdDismissedFullScreenContent() { inter = null; say("Interstitial closed"); loadInter(); }
                @Override public void onAdFailedToShowFullScreenContent(AdError e) { inter = null; say("Interstitial failed to show: " + e.getMessage()); }
            });
            inter.show(MainActivity.this);
        } });
        findViewById(R.id.nativeBtn).setOnClickListener(new View.OnClickListener() { public void onClick(View v) { loadNative(); } });
        findViewById(R.id.reward).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (rewarded == null) { say("Rewarded not ready"); return; }
            rewarded.setFullScreenContentCallback(new FullScreenContentCallback() {
                @Override public void onAdDismissedFullScreenContent() { rewarded = null; say("Rewarded closed"); loadRewarded(); }
            });
            rewarded.show(MainActivity.this, new OnUserEarnedRewardListener() { public void onUserEarnedReward(RewardItem r) {
                coins += r.getAmount(); coinsView.setText("Coins: " + coins); Log.i("adscheck", "reward " + r.getAmount() + " " + r.getType());
            } });
        } });
    }

    boolean started, bannerShown;
    void start() {
        if (started) return; started = true;
        MobileAds.initialize(this, new OnInitializationCompleteListener() { public void onInitializationComplete(InitializationStatus s) {
            Log.i("adscheck", "ads ready: " + s.getAdapterStatusMap().keySet());
        } });
        AdView banner = findViewById(R.id.banner);
        banner.setAdListener(new AdListener() {
            // Google refreshes banners every minute or so: only the first load goes on screen
            @Override public void onAdLoaded() { if (!bannerShown) { bannerShown = true; say("Banner loaded"); } else Log.i("adscheck", "banner refreshed"); }
            @Override public void onAdFailedToLoad(LoadAdError e) { say("Banner failed: " + e.getCode() + " " + e.getMessage()); }
            @Override public void onAdImpression() { Log.i("adscheck", "banner impression"); }
        });
        banner.loadAd(new AdRequest.Builder().build());
        loadInter(); loadRewarded();
    }
    void loadInter() {
        InterstitialAd.load(this, INTER, new AdRequest.Builder().build(), new InterstitialAdLoadCallback() {
            @Override public void onAdLoaded(InterstitialAd a) { inter = a; Log.i("adscheck", "interstitial loaded"); }
            @Override public void onAdFailedToLoad(LoadAdError e) { Log.i("adscheck", "interstitial failed: " + e.getMessage()); }
        });
    }
    void loadRewarded() {
        RewardedAd.load(this, REWARD, new AdRequest.Builder().build(), new RewardedAdLoadCallback() {
            @Override public void onAdLoaded(RewardedAd a) { rewarded = a; Log.i("adscheck", "rewarded loaded"); }
            @Override public void onAdFailedToLoad(LoadAdError e) { Log.i("adscheck", "rewarded failed: " + e.getMessage()); }
        });
    }

    /** a native ad in the app's own layout (R.layout.native_ad), as Google's guide builds one */
    void loadNative() {
        say("Native loading");
        AdLoader loader = new AdLoader.Builder(this, NATIVE)
            .forNativeAd(new NativeAd.OnNativeAdLoadedListener() { public void onNativeAdLoaded(NativeAd ad) {
                if (nativeAd != null) nativeAd.destroy();
                nativeAd = ad; show(ad);
                say("Native: " + ad.getHeadline());
            } })
            .withAdListener(new AdListener() {
                @Override public void onAdFailedToLoad(LoadAdError e) { say("Native failed: " + e.getCode() + " " + e.getMessage()); }
                @Override public void onAdImpression() { Log.i("adscheck", "native impression"); ((TextView) findViewById(R.id.nativeNote)).setText("Native impression"); }
                @Override public void onAdClicked() { Log.i("adscheck", "native click"); ((TextView) findViewById(R.id.nativeNote)).setText("Native click"); }
            })
            .withNativeAdOptions(new NativeAdOptions.Builder().setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT).build())
            .build();
        loader.loadAd(new AdRequest.Builder().build());
    }
    void show(NativeAd ad) {
        NativeAdView v = (NativeAdView) getLayoutInflater().inflate(R.layout.native_ad, null);
        TextView headline = v.findViewById(R.id.ad_headline), body = v.findViewById(R.id.ad_body);
        Button cta = v.findViewById(R.id.ad_cta); ImageView icon = v.findViewById(R.id.ad_icon); MediaView media = v.findViewById(R.id.ad_media);
        headline.setText(ad.getHeadline()); v.setHeadlineView(headline);
        body.setText(ad.getBody()); v.setBodyView(body);
        cta.setText(ad.getCallToAction()); v.setCallToActionView(cta);
        if (ad.getIcon() != null) { icon.setImageDrawable(ad.getIcon().getDrawable()); v.setIconView(icon); } else icon.setVisibility(View.GONE);
        v.setMediaView(media);
        v.setNativeAd(ad);
        android.widget.FrameLayout holder = findViewById(R.id.nativeHolder);
        holder.removeAllViews(); holder.addView(v);
    }
}
