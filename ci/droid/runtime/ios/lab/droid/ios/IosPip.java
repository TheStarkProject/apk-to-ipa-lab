package lab.droid.ios;

import lab.droid.Droid;
import lab.droid.Pip;
import org.robovm.apple.avfoundation.AVPlayerLayer;
import org.robovm.apple.avfoundation.AVSampleBufferDisplayLayer;
import org.robovm.apple.avkit.*;
import org.robovm.apple.coreanimation.CALayer;
import org.robovm.apple.coremedia.CMTime;
import org.robovm.apple.coremedia.CMTimeRange;
import org.robovm.apple.coremedia.CMTimebase;
import org.robovm.apple.coremedia.CMVideoDimensions;
import org.robovm.apple.foundation.NSError;
import org.robovm.objc.block.VoidBooleanBlock;

/**
 * Picture in picture for the video on screen (lab.droid.Pip): a MediaPlayer's AVPlayerLayer, or (iOS 15) the layer
 * MediaCodec video goes to, as ExoPlayer and other players draw. Play and pause in the floating window go to the app's
 * media session, as the lock screen's do; the video's own clock says whether it is paused.
 */
final class IosPip implements Pip.Platform {
    private static AVPictureInPictureController sCtl; private static CALayer sLayer; private static CMTimebase sClock;
    private static boolean sAuto, sActive;
    private static final Object KEEP[] = new Object[2];   // the controller holds its delegates weakly
    static void install() { if (AVPictureInPictureController.isPictureInPictureSupported()) Pip.platform = new IosPip(); }

    /** a video layer came on screen (the newest is the one that floats) */
    static void video(final CALayer l, final CMTimebase clock) {
        if (Pip.platform == null) return;
        IosAv.main(new Runnable() { public void run() {
            if (l == sLayer) return;
            sLayer = l; sClock = clock;
            if (sCtl != null && !sActive) { sCtl = null; }
            if (sAuto) make();
        }});
    }
    static void gone(final CALayer l) { IosAv.main(new Runnable() { public void run() { if (l == sLayer && !sActive) { sLayer = null; sCtl = null; } } }); }

    private static void make() {
        if (sCtl != null || sLayer == null) return;
        try {
            AVPictureInPictureControllerContentSource src;
            if (sLayer instanceof AVPlayerLayer) src = new AVPictureInPictureControllerContentSource((AVPlayerLayer) sLayer);
            else {
                AVPictureInPictureSampleBufferPlaybackDelegateAdapter pd = new AVPictureInPictureSampleBufferPlaybackDelegateAdapter() {
                    @Override public void setPlaying(AVPictureInPictureController c, boolean playing) { command(playing ? "play" : "pause"); }
                    @Override public CMTimeRange pictureInPictureControllerTimeRangeForPlayback(AVPictureInPictureController c) { return new CMTimeRange(CMTime.NegativeInfinity(), CMTime.PositiveInfinity()); }
                    @Override public boolean pictureInPictureControllerIsPlaybackPaused(AVPictureInPictureController c) { return sClock != null && sClock.getRate() == 0; }
                    @Override public void didTransitionToRenderSize(AVPictureInPictureController c, CMVideoDimensions d) { }
                    @Override public void skipByInterval(AVPictureInPictureController c, CMTime t, Runnable done) { command(t.getSeconds() < 0 ? "backward" : "forward"); done.run(); }
                };
                KEEP[1] = pd;
                src = new AVPictureInPictureControllerContentSource((AVSampleBufferDisplayLayer) sLayer, pd);
            }
            AVPictureInPictureController c = new AVPictureInPictureController(src);
            AVPictureInPictureControllerDelegateAdapter d = new AVPictureInPictureControllerDelegateAdapter() {
                @Override public void didStartPictureInPicture(AVPictureInPictureController c) { sActive = true; Pip.changed(true); }
                @Override public void didStopPictureInPicture(AVPictureInPictureController c) { sActive = false; Pip.changed(false); }
                @Override public void failedToStartPictureInPicture(AVPictureInPictureController c, NSError e) { Droid.log("droid: picture in picture didn't start: " + e); }
                @Override public void restoreUserInterfaceForPictureInPictureStop(AVPictureInPictureController c, VoidBooleanBlock done) { done.invoke(true); }
            };
            KEEP[0] = d;
            c.setDelegate(d);
            c.setCanStartPictureInPictureAutomaticallyFromInline(sAuto);
            sCtl = c;
        } catch (Throwable t) { Droid.log("droid: picture in picture: " + t); }
    }
    private static void command(String n) { lab.droid.NowPlaying.Commands to = IosNowPlaying.sTo; if (to != null) to.command(n, 0); else Droid.log("droid: picture in picture " + n + ": the app has no media session"); }

    public boolean enter() {
        final boolean[] ok = { false };
        IosAv.main(new Runnable() { public void run() {
            make();
            if (sCtl == null) { Droid.log("droid: picture in picture: no video on screen"); return; }
            if (sCtl.isPictureInPicturePossible()) { sCtl.startPictureInPicture(); ok[0] = true; }
            else Droid.log("droid: picture in picture not possible yet (the video must be playing)");
        }});
        return ok[0] || sCtl != null;
    }
    public void auto(final boolean on) {
        IosAv.main(new Runnable() { public void run() { sAuto = on; make(); if (sCtl != null) sCtl.setCanStartPictureInPictureAutomaticallyFromInline(on); } });
    }
    public boolean active() { return sActive; }
}
