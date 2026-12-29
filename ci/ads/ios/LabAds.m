// Google's iPhone ads kit (GoogleMobileAds, UserMessagingPlatform) for converted Android apps.
// The runtime's lab.droid.ios.IosAds calls these JNI functions; everything that comes back (loaded, failed, shown,
// reward, paid...) goes to IosAds.ev(id, what, text, a, b) on the main thread. Event numbers: see lab.droid.gms.AdsHost.
// Built by ci/ads/ios.sh for each slice (iPhone, Simulator) next to Google's own static libraries.
#import <objc/message.h>
#import <UIKit/UIKit.h>
#import <GoogleMobileAds/GoogleMobileAds.h>
#import <UserMessagingPlatform/UserMessagingPlatform.h>
#import <AppTrackingTransparency/AppTrackingTransparency.h>
#include <jni.h>

static JavaVM *gVM; static jclass gCls; static jmethodID gEv;

static void ev(int ident, int what, NSString *s, double a, double b) {
  if (!gVM || !gEv) return;
  JNIEnv *env = NULL; BOOL attached = NO;
  if ((*gVM)->GetEnv(gVM, (void **)&env, JNI_VERSION_1_6) != JNI_OK) {
    if ((*gVM)->AttachCurrentThread(gVM, (void **)&env, NULL) != JNI_OK) return;
    attached = YES;
  }
  jstring js = s ? (*env)->NewStringUTF(env, s.UTF8String) : NULL;
  (*env)->CallStaticVoidMethod(env, gCls, gEv, (jint)ident, (jint)what, js, (jdouble)a, (jdouble)b);
  if ((*env)->ExceptionCheck(env)) { (*env)->ExceptionDescribe(env); (*env)->ExceptionClear(env); }
  if (js) (*env)->DeleteLocalRef(env, js);
  if (attached && ![NSThread isMainThread]) (*gVM)->DetachCurrentThread(gVM);
}
static void onMain(dispatch_block_t b) { if ([NSThread isMainThread]) b(); else dispatch_async(dispatch_get_main_queue(), b); }
static NSString *str(JNIEnv *env, jstring s) {
  if (!s) return nil;
  const char *c = (*env)->GetStringUTFChars(env, s, NULL);
  NSString *r = c ? [NSString stringWithUTF8String:c] : nil;
  if (c) (*env)->ReleaseStringUTFChars(env, s, c);
  return r;
}
static UIViewController *top(void) {
  UIWindow *w = nil;
  for (UIScene *sc in UIApplication.sharedApplication.connectedScenes)
    if ([sc isKindOfClass:UIWindowScene.class]) for (UIWindow *x in ((UIWindowScene *)sc).windows) if (x.isKeyWindow) w = x;
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wdeprecated-declarations"
  if (!w) w = UIApplication.sharedApplication.keyWindow;
  if (!w) w = UIApplication.sharedApplication.windows.firstObject;
#pragma clang diagnostic pop
  UIViewController *vc = w.rootViewController;
  while (vc.presentedViewController && !vc.presentedViewController.isBeingDismissed) vc = vc.presentedViewController;
  return vc;
}
static NSString *errText(NSError *e) { return [NSString stringWithFormat:@"%@ (%@ %ld)", e.localizedDescription ?: @"", e.domain ?: @"", (long)e.code]; }

// ---- one object per ad: banner or full-screen ----
@interface LabAd : NSObject <GADBannerViewDelegate, GADFullScreenContentDelegate>
@property(nonatomic) int ident; @property(nonatomic) int kind;
@property(nonatomic, strong) GADBannerView *banner; @property(nonatomic, strong) id full;
@end
@implementation LabAd
- (void)bannerViewDidReceiveAd:(GADBannerView *)v { CGSize z = CGSizeFromGADAdSize(v.adSize); ev(self.ident, 10, v.responseInfo.responseIdentifier, z.width, z.height); }
- (void)bannerView:(GADBannerView *)v didFailToReceiveAdWithError:(NSError *)e { ev(self.ident, 11, errText(e), e.code, 0); }
- (void)bannerViewDidRecordImpression:(GADBannerView *)v { ev(self.ident, 12, nil, 0, 0); }
- (void)bannerViewDidRecordClick:(GADBannerView *)v { ev(self.ident, 13, nil, 0, 0); }
- (void)bannerViewWillPresentScreen:(GADBannerView *)v { ev(self.ident, 14, nil, 0, 0); }
- (void)bannerViewDidDismissScreen:(GADBannerView *)v { ev(self.ident, 15, nil, 0, 0); }
- (void)bannerView:(GADBannerView *)v didRecordPaidEventWithAdValue:(GADAdValue *)value { [self paid:value]; }
- (void)adDidRecordImpression:(id<GADFullScreenPresentingAd>)ad { ev(self.ident, 12, nil, 0, 0); }
- (void)adDidRecordClick:(id<GADFullScreenPresentingAd>)ad { ev(self.ident, 13, nil, 0, 0); }
- (void)adWillPresentFullScreenContent:(id<GADFullScreenPresentingAd>)ad { ev(self.ident, 14, nil, 0, 0); }
- (void)adDidDismissFullScreenContent:(id<GADFullScreenPresentingAd>)ad { ev(self.ident, 15, nil, 0, 0); }
- (void)ad:(id<GADFullScreenPresentingAd>)ad didFailToPresentFullScreenContentWithError:(NSError *)e { ev(self.ident, 16, errText(e), e.code, 0); }
- (void)ad:(id<GADFullScreenPresentingAd>)ad didRecordPaidEventWithAdValue:(GADAdValue *)value { [self paid:value]; }
- (void)paid:(GADAdValue *)v {
  double micros = [[v.value decimalNumberByMultiplyingByPowerOf10:6] doubleValue];
  ev(self.ident, 18, v.currencyCode, micros, (double)v.precision);
}
@end

static NSMutableDictionary<NSNumber *, LabAd *> *gAds;
static GADRequest *gRequest(void) { return [GADRequest request]; }

// ---- JNI ----
#define J(name) Java_lab_droid_ios_IosAds_##name

// start(testDevices "a,b", childTag -1/0/1, underAgeTag -1/0/1, maxRating "G"/"PG"/"T"/"MA"/"", consent 0 none / 1 ask Google's
// consent form if the app's AdMob account has one, att 0/1 ask App Tracking Transparency first): the init result comes as
// event 1 (text = adapter names) on id 0
JNIEXPORT void JNICALL J(start0)(JNIEnv *env, jclass cls, jstring devices, jint child, jint underAge, jstring rating, jint consent, jint att) {
  if (!gVM) { (*env)->GetJavaVM(env, &gVM); gCls = (*env)->NewGlobalRef(env, cls); gEv = (*env)->GetStaticMethodID(env, cls, "ev", "(IILjava/lang/String;DD)V"); }
  NSString *dev = str(env, devices), *rat = str(env, rating);
  onMain(^{
    if (!gAds) gAds = [NSMutableDictionary dictionary];
    GADRequestConfiguration *rc = GADMobileAds.sharedInstance.requestConfiguration;
    if (dev.length) {
      NSMutableArray *ids = [NSMutableArray array];
      for (NSString *d in [dev componentsSeparatedByString:@","]) if (d.length) [ids addObject:d];
#if TARGET_OS_SIMULATOR
      [ids addObject:@"Simulator"];
#endif
      rc.testDeviceIdentifiers = ids;
    }
    if (child == 1) rc.ageRestrictedTreatment = GADAgeRestrictedTreatmentChild;
    else if (underAge == 1) rc.ageRestrictedTreatment = GADAgeRestrictedTreatmentTeen;
    if ([rat isEqualToString:@"G"]) rc.maxAdContentRating = GADMaxAdContentRatingGeneral;
    else if ([rat isEqualToString:@"PG"]) rc.maxAdContentRating = GADMaxAdContentRatingParentalGuidance;
    else if ([rat isEqualToString:@"T"]) rc.maxAdContentRating = GADMaxAdContentRatingTeen;
    else if ([rat isEqualToString:@"MA"]) rc.maxAdContentRating = GADMaxAdContentRatingMatureAudience;
    void (^go)(void) = ^{
      [GADMobileAds.sharedInstance startWithCompletionHandler:^(GADInitializationStatus *st) {
        ev(0, 1, [st.adapterStatusesByClassName.allKeys componentsJoinedByString:@","], 0, 0);
      }];
    };
    void (^tracking)(void) = ^{
      if (att && ATTrackingManager.trackingAuthorizationStatus == ATTrackingManagerAuthorizationStatusNotDetermined) {
        [ATTrackingManager requestTrackingAuthorizationWithCompletionHandler:^(ATTrackingManagerAuthorizationStatus s) { onMain(go); }];
      } else go();
    };
    if (!consent) { tracking(); return; }
    // Google's consent message (GDPR and US states), when the developer set one up in their AdMob account
    UMPRequestParameters *p = [[UMPRequestParameters alloc] init];
    if (underAge == 1) p.tagForUnderAgeOfConsent = YES;
    [UMPConsentInformation.sharedInstance requestConsentInfoUpdateWithParameters:p completionHandler:^(NSError *e) {
      if (e) { ev(0, 2, errText(e), e.code, 0); tracking(); return; }
      [UMPConsentForm loadAndPresentIfRequiredFromViewController:top() completionHandler:^(NSError *fe) {
        if (fe) ev(0, 2, errText(fe), fe.code, 0);
        if (UMPConsentInformation.sharedInstance.canRequestAds) tracking();
        else ev(0, 3, @"no consent to show ads", 0, 0);
      }];
    }];
  });
}

// a banner inside the Android view's own UIView (host): kind 0 fixed w x h points, 1 anchored adaptive (w), 2 inline
// adaptive (w, max h), 3 fluid
JNIEXPORT void JNICALL J(banner0)(JNIEnv *env, jclass cls, jint ident, jlong host, jstring unit, jint kind, jdouble w, jdouble h) {
  NSString *u = str(env, unit);
  UIView *hv = (__bridge UIView *)(void *)(intptr_t)host;
  onMain(^{
    LabAd *a = gAds[@(ident)];
    GADAdSize sz;
    switch (kind) {
      case 1: sz = GADCurrentOrientationAnchoredAdaptiveBannerAdSizeWithWidth(w); break;
      case 2: sz = h > 0 ? GADInlineAdaptiveBannerAdSizeWithWidthAndMaxHeight(w, h) : GADCurrentOrientationInlineAdaptiveBannerAdSizeWithWidth(w); break;
      case 3: sz = GADAdSizeFluid; break;
      default: sz = GADAdSizeFromCGSize(CGSizeMake(w, h));
    }
    if (!a) {
      a = [LabAd new]; a.ident = ident; a.kind = -1; gAds[@(ident)] = a;
      a.banner = [[GADBannerView alloc] initWithAdSize:sz];
      a.banner.delegate = a;
    } else a.banner.adSize = sz;
    a.banner.adUnitID = u;
    a.banner.rootViewController = top();
    if (a.banner.superview != hv) {
      [a.banner removeFromSuperview];
      [hv addSubview:a.banner];
    }
    hv.clipsToBounds = NO;
    CGSize z = CGSizeFromGADAdSize(sz);
    if (kind == 3) z = hv.bounds.size;
    a.banner.frame = CGRectMake((hv.bounds.size.width - z.width) / 2, 0, z.width, z.height);
    a.banner.autoresizingMask = UIViewAutoresizingFlexibleLeftMargin | UIViewAutoresizingFlexibleRightMargin;
    [a.banner loadRequest:gRequest()];
  });
}
// the Android view moved or changed size: keep the banner centred at the top
JNIEXPORT void JNICALL J(place0)(JNIEnv *env, jclass cls, jint ident) {
  onMain(^{
    LabAd *a = gAds[@(ident)]; UIView *hv = a.banner.superview; if (!hv) return;
    CGRect f = a.banner.frame; f.origin.x = (hv.bounds.size.width - f.size.width) / 2; f.origin.y = 0; a.banner.frame = f;
  });
}

// full-screen ads: kind 0 interstitial, 1 rewarded, 2 rewarded interstitial, 3 app open
JNIEXPORT void JNICALL J(load0)(JNIEnv *env, jclass cls, jint ident, jint kind, jstring unit) {
  NSString *u = str(env, unit);
  onMain(^{
    LabAd *a = [LabAd new]; a.ident = ident; a.kind = kind; gAds[@(ident)] = a;
    void (^done)(id, NSError *) = ^(id ad, NSError *e) {
      if (!ad || e) { [gAds removeObjectForKey:@(ident)]; ev(ident, 11, e ? errText(e) : @"no ad", e ? e.code : 1, 0); return; }
      a.full = ad; [ad setFullScreenContentDelegate:a];
      NSString *rtype = nil; double ramount = 0;
      if ([ad respondsToSelector:@selector(adReward)]) { GADAdReward *r = [ad adReward]; rtype = r.type; ramount = r.amount.doubleValue; }
      ev(ident, 10, rtype, ramount, 0);
    };
    if (kind == 1) [GADRewardedAd loadWithAdUnitID:u request:gRequest() completionHandler:^(GADRewardedAd *ad, NSError *e) { done(ad, e); }];
    else if (kind == 2) [GADRewardedInterstitialAd loadWithAdUnitID:u request:gRequest() completionHandler:^(GADRewardedInterstitialAd *ad, NSError *e) { done(ad, e); }];
    else if (kind == 3) [GADAppOpenAd loadWithAdUnitID:u request:gRequest() completionHandler:^(GADAppOpenAd *ad, NSError *e) { done(ad, e); }];
    else [GADInterstitialAd loadWithAdUnitID:u request:gRequest() completionHandler:^(GADInterstitialAd *ad, NSError *e) { done(ad, e); }];
  });
}
JNIEXPORT void JNICALL J(show0)(JNIEnv *env, jclass cls, jint ident) {
  onMain(^{
    LabAd *a = gAds[@(ident)];
    if (!a.full) { ev(ident, 16, @"the ad isn't loaded", 0, 0); return; }
    UIViewController *vc = top();
    NSError *e = nil;
    if ([a.full respondsToSelector:@selector(canPresentFromRootViewController:error:)] && ![a.full canPresentFromRootViewController:vc error:&e]) {
      ev(ident, 16, e ? errText(e) : @"can't show", e ? e.code : 0, 0); return;
    }
    if (a.kind == 1 || a.kind == 2) {
      id ad = a.full; int ident2 = ident;
      [ad presentFromRootViewController:vc userDidEarnRewardHandler:^{
        GADAdReward *r = [ad adReward]; ev(ident2, 17, r.type, r.amount.doubleValue, 0);
      }];
    } else [a.full presentFromRootViewController:vc];
  });
}
JNIEXPORT void JNICALL J(free0)(JNIEnv *env, jclass cls, jint ident) {
  onMain(^{
    LabAd *a = gAds[@(ident)]; if (!a) return;
    a.banner.delegate = nil; [a.banner removeFromSuperview]; a.banner = nil;
    if (a.full) [a.full setFullScreenContentDelegate:nil];
    [gAds removeObjectForKey:@(ident)];
  });
}
JNIEXPORT void JNICALL J(volume0)(JNIEnv *env, jclass cls, jfloat v, jint muted) {
  onMain(^{ if (v >= 0) GADMobileAds.sharedInstance.applicationVolume = v; if (muted >= 0) GADMobileAds.sharedInstance.applicationMuted = muted != 0; });
}
JNIEXPORT void JNICALL J(inspector0)(JNIEnv *env, jclass cls) {
  onMain(^{ [GADMobileAds.sharedInstance presentAdInspectorFromViewController:top() completionHandler:^(NSError *e) { ev(0, 4, e ? errText(e) : nil, 0, 0); }]; });
}

// ---- the app's own consent calls (com.google.android.ump): op 0 update (event 30/31), 1 load and show if required
// (event 32), 2 privacy options form (event 32), 3 reset, 4 load a form (event 33/34), 5 show the loaded form (event 32)
static UMPConsentForm *gForm;
JNIEXPORT void JNICALL J(consent0)(JNIEnv *env, jclass cls, jint ident, jint op, jint underAge, jint geography, jstring devices) {
  NSString *dev = str(env, devices);
  if (!gVM) { (*env)->GetJavaVM(env, &gVM); gCls = (*env)->NewGlobalRef(env, cls); gEv = (*env)->GetStaticMethodID(env, cls, "ev", "(IILjava/lang/String;DD)V"); }
  onMain(^{
    void (^dismissed)(NSError *) = ^(NSError *e) { ev(ident, 32, e ? errText(e) : nil, e ? e.code : 0, 0); };
    switch (op) {
      case 0: {
        UMPRequestParameters *p = [[UMPRequestParameters alloc] init];
        p.tagForUnderAgeOfConsent = underAge == 1;
        if (geography > 0 || dev.length) {
          UMPDebugSettings *d = [[UMPDebugSettings alloc] init];
          if (geography > 0) d.geography = (UMPDebugGeography)geography;
          if (dev.length) d.testDeviceIdentifiers = [dev componentsSeparatedByString:@","];
          p.debugSettings = d;
        }
        [UMPConsentInformation.sharedInstance requestConsentInfoUpdateWithParameters:p completionHandler:^(NSError *e) {
          if (e) ev(ident, 31, errText(e), e.code, 0); else ev(ident, 30, nil, 0, 0);
        }];
        break;
      }
      case 1: { [UMPConsentForm loadAndPresentIfRequiredFromViewController:top() completionHandler:dismissed]; break; }
      case 2: { [UMPConsentForm presentPrivacyOptionsFormFromViewController:top() completionHandler:dismissed]; break; }
      case 3: { [UMPConsentInformation.sharedInstance reset]; break; }
      case 4: {
        [UMPConsentForm loadWithCompletionHandler:^(UMPConsentForm *f, NSError *e) {
          if (e || !f) ev(ident, 34, e ? errText(e) : @"no form", e ? e.code : 0, 0); else { gForm = f; ev(ident, 33, nil, 0, 0); }
        }];
        break;
      }
      case 5: { if (gForm) { UMPConsentForm *f = gForm; gForm = nil; [f presentFromViewController:top() completionHandler:dismissed]; } else dismissed(nil); break; }
    }
  });
}
// consent state: what 0 consentStatus (UMP: 0 unknown, 1 required, 2 not required, 3 obtained), 1 canRequestAds,
// 2 privacy options (0 unknown, 1 required, 2 not required), 3 form available
JNIEXPORT jint JNICALL J(state0)(JNIEnv *env, jclass cls, jint what) {
  __block jint r = 0;
  void (^q)(void) = ^{
    UMPConsentInformation *c = UMPConsentInformation.sharedInstance;
    switch (what) {
      case 0: r = (jint)c.consentStatus; break;
      case 1: r = c.canRequestAds ? 1 : 0; break;
      case 2: r = (jint)c.privacyOptionsRequirementStatus; break;
      case 3: r = c.formStatus == UMPFormStatusAvailable ? 1 : 0; break;
    }
  };
  if ([NSThread isMainThread]) q(); else dispatch_sync(dispatch_get_main_queue(), q);
  return r;
}

// ---- native ads: the app's own layout (its Android views), with Google's native ad view laid over it ----
// The overlay passes touches through everywhere but on the asset views, which are clear stand-ins in the places of the
// app's own headline, button, icon... so taps there are Google's clicks, and Google counts the impression on it. The
// media view and the AdChoices mark are Google's own views, in the places of the app's MediaView and AdChoicesView.
@interface LabNativeView : GADNativeAdView @end
@implementation LabNativeView
- (UIView *)hitTest:(CGPoint)p withEvent:(UIEvent *)e { UIView *h = [super hitTest:p withEvent:e]; return h == self ? nil : h; }
@end

@interface LabNative : NSObject <GADNativeAdDelegate, GADVideoControllerDelegate>
@property(nonatomic) int key; @property(nonatomic) int playback; @property(nonatomic) BOOL muted; @property(nonatomic) unsigned shownMask;
@property(nonatomic, strong) GADNativeAd *ad; @property(nonatomic, strong) LabNativeView *view; @property(nonatomic, strong) NSArray<UIView *> *parts;
@end
@implementation LabNative
- (void)nativeAdDidRecordImpression:(GADNativeAd *)a { ev(self.key, 12, nil, 0, 0); }
- (void)nativeAdDidRecordClick:(GADNativeAd *)a { ev(self.key, 13, nil, 0, 0); }
- (void)nativeAdWillPresentScreen:(GADNativeAd *)a { ev(self.key, 14, nil, 0, 0); }
- (void)nativeAdDidDismissScreen:(GADNativeAd *)a { ev(self.key, 15, nil, 0, 0); }
- (void)videoControllerDidPlayVideo:(GADVideoController *)v { if (self.playback == 0) ev(self.key, 26, nil, 0, 0); self.playback = 1; ev(self.key, 22, nil, 0, 0); }
- (void)videoControllerDidPauseVideo:(GADVideoController *)v { self.playback = 2; ev(self.key, 23, nil, 0, 0); }
- (void)videoControllerDidEndVideoPlayback:(GADVideoController *)v { self.playback = 3; ev(self.key, 24, nil, 0, 0); }
- (void)videoControllerDidMuteVideo:(GADVideoController *)v { self.muted = YES; ev(self.key, 25, nil, 1, 0); }
- (void)videoControllerDidUnmuteVideo:(GADVideoController *)v { self.muted = NO; ev(self.key, 25, nil, 0, 0); }
@end

@interface LabLoader : NSObject <GADNativeAdLoaderDelegate>
@property(nonatomic) int ident; @property(nonatomic, strong) GADAdLoader *loader;
@end
static NSMutableDictionary<NSNumber *, LabNative *> *gNatives;
static NSMutableDictionary<NSNumber *, LabLoader *> *gLoaders;
static int gNextNative = 1 << 24;
@implementation LabLoader
- (void)adLoader:(GADAdLoader *)l didReceiveNativeAd:(GADNativeAd *)ad {
  LabNative *n = [LabNative new]; n.key = gNextNative++; n.ad = ad; n.muted = YES;
  ad.delegate = n; ad.mediaContent.videoController.delegate = n; ad.rootViewController = top();
  int key = n.key;
  ad.paidEventHandler = ^(GADAdValue *v) { double micros = [[v.value decimalNumberByMultiplyingByPowerOf10:6] doubleValue]; ev(key, 18, v.currencyCode, micros, (double)v.precision); };
  gNatives[@(n.key)] = n;
  ev(self.ident, 20, nil, n.key, 0);
}
- (void)adLoader:(GADAdLoader *)l didFailToReceiveAdWithError:(NSError *)e { ev(self.ident, 11, errText(e), e.code, 0); [gLoaders removeObjectForKey:@(self.ident)]; }
- (void)adLoaderDidFinishLoading:(GADAdLoader *)l { ev(self.ident, 21, nil, 0, 0); [gLoaders removeObjectForKey:@(self.ident)]; }
@end

static void syncMain(dispatch_block_t b) { if ([NSThread isMainThread]) b(); else dispatch_sync(dispatch_get_main_queue(), b); }
static GADNativeAdImage *image(GADNativeAd *ad, int which) {
  if (which == -1) return ad.icon;
  if (which == -2) return ad.images.firstObject;
  return which >= 0 && which < (int)ad.images.count ? ad.images[which] : nil;
}

// load up to count native ads for the loader id: aspect is Android's NATIVE_MEDIA_ASPECT_RATIO_* (the iPhone kit numbers
// them the same way), adChoices Android's ADCHOICES_* corner (-1 to leave either)
JNIEXPORT void JNICALL J(nativeLoad0)(JNIEnv *env, jclass cls, jint ident, jstring unit, jint count, jint aspect, jint adChoices, jint startMuted, jint customControls, jint clickToExpand, jint multiple) {
  NSString *u = str(env, unit);
  onMain(^{
    if (!gNatives) { gNatives = [NSMutableDictionary dictionary]; gLoaders = [NSMutableDictionary dictionary]; }
    NSMutableArray *opts = [NSMutableArray array];
    if (aspect >= 0) { GADNativeAdMediaAdLoaderOptions *m = [GADNativeAdMediaAdLoaderOptions new]; m.mediaAspectRatio = (GADMediaAspectRatio)aspect; [opts addObject:m]; }
    if (adChoices >= 0) {
      GADNativeAdViewAdOptions *o = [GADNativeAdViewAdOptions new];
      // Android: 0 top left, 1 top right, 2 bottom right, 3 bottom left; iPhone: 0 top right, 1 top left, 2 bottom right, 3 bottom left
      o.preferredAdChoicesPosition = adChoices == 0 ? GADAdChoicesPositionTopLeftCorner : adChoices == 2 ? GADAdChoicesPositionBottomRightCorner : adChoices == 3 ? GADAdChoicesPositionBottomLeftCorner : GADAdChoicesPositionTopRightCorner;
      [opts addObject:o];
    }
    GADVideoOptions *v = [GADVideoOptions new]; v.startMuted = startMuted != 0; v.customControlsRequested = customControls != 0; v.clickToExpandRequested = clickToExpand != 0; [opts addObject:v];
    if (count > 1) { GADMultipleAdsAdLoaderOptions *c = [GADMultipleAdsAdLoaderOptions new]; c.numberOfAds = count; [opts addObject:c]; }
    if (multiple) { GADNativeAdImageAdLoaderOptions *i = [GADNativeAdImageAdLoaderOptions new]; i.shouldRequestMultipleImages = YES; [opts addObject:i]; }
    LabLoader *l = [LabLoader new]; l.ident = ident;
    l.loader = [[GADAdLoader alloc] initWithAdUnitID:u rootViewController:top() adTypes:@[ GADAdLoaderAdTypeNative ] options:opts];
    l.loader.delegate = l;
    gLoaders[@(ident)] = l;
    [l.loader loadRequest:gRequest()];
  });
}
// a text asset: 0 headline, 1 body, 2 call to action, 3 advertiser, 4 store, 5 price, 6 response id, 7 adapter class,
// 100 + i the web address of image i (-1 icon, -2 main image)
JNIEXPORT jstring JNICALL J(nativeText0)(JNIEnv *env, jclass cls, jint key, jint what) {
  __block NSString *s = nil;
  syncMain(^{
    GADNativeAd *a = gNatives[@(key)].ad; if (!a) return;
    switch (what) {
      case 0: s = a.headline; break;
      case 1: s = a.body; break;
      case 2: s = a.callToAction; break;
      case 3: s = a.advertiser; break;
      case 4: s = a.store; break;
      case 5: s = a.price; break;
      case 6: s = a.responseInfo.responseIdentifier; break;
      case 7: s = a.responseInfo.loadedAdNetworkResponseInfo.adNetworkClassName; break;
      default: if (what >= 98) s = image(a, what - 100).imageURL.absoluteString;
    }
  });
  return s ? (*env)->NewStringUTF(env, s.UTF8String) : NULL;
}
// a number: 0 star rating (-1 none), 1 media aspect ratio, 2 has video, 3 video length, 4 video position, 5 image count,
// 6 has icon, 7 playback (Android's PLAYBACK_STATE_*), 8 muted, 100 + i an image's scale, 200 + i its width, 300 + i its height
JNIEXPORT jdouble JNICALL J(nativeNum0)(JNIEnv *env, jclass cls, jint key, jint what) {
  __block double r = 0;
  syncMain(^{
    LabNative *n = gNatives[@(key)]; GADNativeAd *a = n.ad; if (!a) return;
    switch (what) {
      case 0: r = a.starRating ? a.starRating.doubleValue : -1; break;
      case 1: r = a.mediaContent.aspectRatio; break;
      case 2: r = a.mediaContent.hasVideoContent ? 1 : 0; break;
      case 3: r = a.mediaContent.duration; break;
      case 4: r = a.mediaContent.currentTime; break;
      case 5: r = a.images.count; break;
      case 6: r = a.icon ? 1 : 0; break;
      case 7: r = n.playback ? n.playback : (a.mediaContent.hasVideoContent ? 5 : 0); break;
      case 8: r = n.muted ? 1 : 0; break;
      default: {
        if (what < 98 || what >= 400) break;
        int base = what >= 298 ? 300 : what >= 198 ? 200 : 100;
        GADNativeAdImage *i = image(a, what - base);
        if (!i) break;
        if (base == 100) r = i.scale; else if (i.image) r = base == 200 ? i.image.size.width * i.image.scale : i.image.size.height * i.image.scale;
      }
    }
  });
  return r;
}
// an image's PNG bytes: -1 icon, -2 main image, 0.. the images
JNIEXPORT jbyteArray JNICALL J(nativeImage0)(JNIEnv *env, jclass cls, jint key, jint which) {
  __block NSData *d = nil;
  syncMain(^{
    GADNativeAd *a = gNatives[@(key)].ad; if (!a) return;
    UIImage *im = which == -2 && a.mediaContent.mainImage ? a.mediaContent.mainImage : image(a, which).image;
    if (im) d = UIImagePNGRepresentation(im);
  });
  if (!d) return NULL;
  jbyteArray out = (*env)->NewByteArray(env, (jsize)d.length);
  if (out) (*env)->SetByteArrayRegion(env, out, 0, (jsize)d.length, (const jbyte *)d.bytes);
  return out;
}
// lay Google's native ad view over the app's ad view (host: the UIView of its overlay frame). rects: 11 x (x, y, w, h)
// points inside host, w <= 0 for none: headline, call to action, icon, body, advertiser, store, price, image, star
// rating, media, AdChoices
JNIEXPORT void JNICALL J(nativeShow0)(JNIEnv *env, jclass cls, jlong host, jint key, jfloatArray rects) {
  float r[44] = { 0 };
  jsize n0 = rects ? (*env)->GetArrayLength(env, rects) : 0;
  if (n0 > 0) (*env)->GetFloatArrayRegion(env, rects, 0, n0 < 44 ? n0 : 44, r);
  UIView *hv = (__bridge UIView *)(void *)(intptr_t)host;
  NSData *rd = [NSData dataWithBytes:r length:sizeof(r)];
  onMain(^{
    LabNative *n = gNatives[@(key)]; if (!n || !hv) return;
    const float *q = rd.bytes;
    if (!n.view) {
      n.view = [[LabNativeView alloc] initWithFrame:hv.bounds];
      n.view.backgroundColor = UIColor.clearColor;
      NSMutableArray *ps = [NSMutableArray array];
      for (int i = 0; i < 11; i++) {
        UIView *p = i == 9 ? [[GADMediaView alloc] initWithFrame:CGRectZero] : i == 10 ? [[GADAdChoicesView alloc] initWithFrame:CGRectZero] : [[UIView alloc] initWithFrame:CGRectZero];
        if (i < 9) p.backgroundColor = UIColor.clearColor;
        p.hidden = YES; [n.view addSubview:p]; [ps addObject:p];
      }
      n.parts = ps;
    }
    if (n.view.superview != hv) { [n.view removeFromSuperview]; [hv addSubview:n.view]; }
    [hv bringSubviewToFront:n.view];
    hv.clipsToBounds = NO;
    n.view.frame = hv.bounds;
    unsigned mask = 0;
    for (int i = 0; i < 11; i++) {
      UIView *p = n.parts[i];
      if (q[i * 4 + 2] > 0 && q[i * 4 + 3] > 0) { p.frame = CGRectMake(q[i * 4], q[i * 4 + 1], q[i * 4 + 2], q[i * 4 + 3]); p.hidden = NO; mask |= 1u << i; }
      else p.hidden = YES;
    }
    if (mask != n.shownMask || n.view.nativeAd != n.ad) {
      // which of the app's views exist changed (or the first time): register them again, then the ad
      n.view.nativeAd = nil;
      NSArray *ps = n.parts;
      n.view.headlineView = mask & 1 ? ps[0] : nil;
      n.view.callToActionView = mask & 2 ? ps[1] : nil;
      n.view.iconView = mask & 4 ? ps[2] : nil;
      n.view.bodyView = mask & 8 ? ps[3] : nil;
      n.view.advertiserView = mask & 16 ? ps[4] : nil;
      n.view.storeView = mask & 32 ? ps[5] : nil;
      n.view.priceView = mask & 64 ? ps[6] : nil;
      n.view.imageView = mask & 128 ? ps[7] : nil;
      n.view.starRatingView = mask & 256 ? ps[8] : nil;
      if (mask & 512) { ((GADMediaView *)ps[9]).mediaContent = n.ad.mediaContent; n.view.mediaView = (GADMediaView *)ps[9]; } else n.view.mediaView = nil;
      n.view.adChoicesView = mask & 1024 ? (GADAdChoicesView *)ps[10] : nil;
      n.shownMask = mask;
      n.view.nativeAd = n.ad;
    }
  });
}
// muting a native ad's video: the kit's selector changed between versions (setMute:, then the muted property)
static void setMuted(GADVideoController *v, BOOL m) {
  SEL s = [v respondsToSelector:NSSelectorFromString(@"setMute:")] ? NSSelectorFromString(@"setMute:") : NSSelectorFromString(@"setMuted:");
  if ([v respondsToSelector:s]) ((void (*)(id, SEL, BOOL))objc_msgSend)(v, s, m);
}
// the app's video calls: 0 play, 1 pause, 2 stop, 3 mute, 4 unmute
JNIEXPORT void JNICALL J(nativeVideo0)(JNIEnv *env, jclass cls, jint key, jint op) {
  onMain(^{
    GADVideoController *v = gNatives[@(key)].ad.mediaContent.videoController; if (!v) return;
    switch (op) { case 0: [v play]; break; case 1: [v pause]; break; case 2: [v stop]; break; case 3: case 4: setMuted(v, op == 3); break; }
  });
}
JNIEXPORT void JNICALL J(nativeFree0)(JNIEnv *env, jclass cls, jint key) {
  onMain(^{
    LabNative *n = gNatives[@(key)]; if (!n) return;
    n.view.nativeAd = nil; [n.view removeFromSuperview]; n.view = nil;
    n.ad.delegate = nil; n.ad.mediaContent.videoController.delegate = nil;
    [gNatives removeObjectForKey:@(key)];
  });
}
// the IAB consent keys the app's own consent message wrote (IABTCF_..., IABGPP_..., IABUSPrivacy_String): Google's
// iPhone kit reads them from the user defaults. kind 0 remove, 1 text, 2 number
JNIEXPORT void JNICALL J(pref0)(JNIEnv *env, jclass cls, jstring key, jstring text, jlong number, jint kind) {
  NSString *k = str(env, key), *t = str(env, text);
  if (!k.length) return;
  if (![k hasPrefix:@"IABTCF_"] && ![k hasPrefix:@"IABGPP_"] && ![k isEqualToString:@"IABUSPrivacy_String"]) return;   // consent keys only
  NSUserDefaults *u = NSUserDefaults.standardUserDefaults;
  if (kind == 1 && t) [u setObject:t forKey:k]; else if (kind == 2) [u setInteger:(NSInteger)number forKey:k]; else [u removeObjectForKey:k];
}
