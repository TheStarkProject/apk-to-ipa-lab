// Test hook for ci/sim/run.sh's "rotate" step: turns a Simulator app's screen sideways and back, as a phone turned in
// the hand does. simctl has no rotate command and the Simulator here has no window to send keys to, so run.sh loads
// this into the app (DYLD_INSERT_LIBRARIES) and writes "N left|right|portrait" into the file LAB_ROTATE_FILE names.
// iOS 16+: the window scene is asked for the new orientation (what a video player does); older iOS: the device's
// orientation is set and the screens asked to follow. An app that only allows portrait refuses, as it would on a phone.
// Only ever loaded by the test bench; never part of a converted app.
#import <UIKit/UIKit.h>

static NSString *lab_last = @"";

static void lab_apply(NSString *w) {
    UIInterfaceOrientationMask m = UIInterfaceOrientationMaskPortrait; UIInterfaceOrientation o = UIInterfaceOrientationPortrait;
    if ([w hasSuffix:@"left"]) { m = UIInterfaceOrientationMaskLandscapeLeft; o = UIInterfaceOrientationLandscapeLeft; }
    else if ([w hasSuffix:@"right"]) { m = UIInterfaceOrientationMaskLandscapeRight; o = UIInterfaceOrientationLandscapeRight; }
    if (@available(iOS 16.0, *)) {
        for (UIScene *s in UIApplication.sharedApplication.connectedScenes) {
            if (![s isKindOfClass:UIWindowScene.class]) continue;
            UIWindowScene *ws = (UIWindowScene *)s;
            for (UIWindow *win in ws.windows) [win.rootViewController setNeedsUpdateOfSupportedInterfaceOrientations];
            UIWindowSceneGeometryPreferencesIOS *p = [[UIWindowSceneGeometryPreferencesIOS alloc] initWithInterfaceOrientations:m];
            [ws requestGeometryUpdateWithPreferences:p errorHandler:^(NSError *e) { NSLog(@"lab-rotate: refused %@: %@", w, e.localizedDescription); }];
        }
    } else {
        [UIDevice.currentDevice setValue:@(o) forKey:@"orientation"];
        [UIViewController attemptRotationToDeviceOrientation];
    }
    NSLog(@"lab-rotate: asked for %@", w);
}

__attribute__((constructor)) static void lab_rotate_init(void) {
    NSString *f = NSProcessInfo.processInfo.environment[@"LAB_ROTATE_FILE"];
    if (!f.length) return;
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSTimer scheduledTimerWithTimeInterval:0.5 repeats:YES block:^(NSTimer *t) {
            NSString *w = [NSString stringWithContentsOfFile:f encoding:NSUTF8StringEncoding error:nil] ?: @"";
            w = [w stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
            if (w.length && ![w isEqualToString:lab_last]) { lab_last = w; lab_apply(w); }
        }];
    });
}
