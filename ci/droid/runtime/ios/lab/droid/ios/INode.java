package lab.droid.ios;

import android.view.View;
import lab.droid.*;
import org.robovm.apple.coregraphics.*;
import org.robovm.apple.foundation.*;
import org.robovm.objc.block.*;
import org.robovm.apple.uikit.*;

/**
 * One Android view on iPhone: a UIView that paints itself with the shared {@link Painter} (so it looks like Android, not
 * like iOS), takes taps the Android way, and for scroll views and text fields uses UIKit's own scrolling and keyboard.
 */
final class INode extends Node {
    final IosBackend be; final UIView view; final UIView content;  // content: where children go (the scroll view itself for scrolls)
    UITextField field; UITextView area;
    IWeb web;   // kind "web": a WKWebView filling the view
    boolean pressed;

    /** the video or camera sink drawn into this view (IosAv), if any */
    Object avSink;
    INode(IosBackend be, String kind, View owner) {
        super(kind, owner);
        this.be = be;
        lab.droid.Leaks.track(this, "iPhone view");
        if (isScroll()) { Scroll s = new Scroll(this); view = s; content = s; } else { view = new Paint(this); content = view; }
        if (!FLAT) setupView();   // flat views: set up only when the node first goes on screen as a view of its own
        if (kind.equals("web")) web = new IWeb(be, real());   // a WKWebView fills the view: always a view of its own
        // a text box is painted like a label until it is first tapped; only then does it get UIKit's text field.
        // The first UITextField put on screen makes UIKit load its text input system, which took 2 to 9 s on the
        // lab's Simulator while opening a screen with a search box (AntennaPod's Add podcast); on a tap the keyboard
        // is on its way anyway
    }
    // ---- flat views (LabFlatViews): a leaf label, image or plain view with no touches of its own is painted into its
    // parent's view instead of getting a UIView of its own. Fewer UIViews means less for UIKit to add, lay out, keep a
    // backing store for and draw when a screen opens. A flat node turns into a real view as soon as it needs one: it
    // gets children or touch handlers, fades or turns, keeps moving inside its parent, or would be hidden under an
    // earlier real sibling it overlaps (UIKit draws the parent's own layer under all its subviews).
    static final boolean FLAT = flatSwitch();
    private static boolean flatSwitch() {
        boolean on = true;   // the default; Info.plist LabFlatViews (YES/NO) overrides it
        try {
            NSObject v = NSBundle.getMainBundle().getInfoDictionary().get(new NSString("LabFlatViews"));
            if (v instanceof NSNumber) on = ((NSNumber) v).booleanValue();
            else if (v instanceof NSString) on = !v.toString().matches("(?i)no|false|0");
        } catch (Throwable e) {}
        return on;
    }
    boolean flat;            // painted by the parent, own UIView unused
    private boolean live;    // own UIView set up (and, for a child, in its parent's view)
    private boolean pinned;  // someone uses this node's UIView directly: never flat
    private int moves;       // position changes at the same size, between paints, while flat (a moving view is better off real)
    private boolean painted; // painted by the parent since its last move
    // lab runs: how many nodes went flat, and why flat ones turned real (0 children, 1 touches, 2 fade or turn, 3 moving, 4 overlap, 5 used directly)
    static int flats; static final int[] WHY = new int[6]; private static long whyLogged; private static int whySum;
    private float lx, ly, lw, lh;   // where the parent last painted it (px)
    private UIAccessibilityElement ax;

    private void setupView() {
        if (live) return;
        live = true;
        if (view instanceof Scroll) {
            Scroll s = (Scroll) view;
            s.setShowsHorizontalScrollIndicator(kind.equals("hscroll")); s.setShowsVerticalScrollIndicator(kind.equals("scroll"));
            s.setDelaysContentTouches(false); s.setCanCancelContentTouches(true);
            s.setContentInsetAdjustmentBehavior(UIScrollViewContentInsetAdjustmentBehavior.Never);
        }
        view.setOpaque(false);   // a new UIView has no background colour and does not clip already: no calls for those
        view.setContentMode(UIViewContentMode.Redraw);
        view.setMultipleTouchEnabled(true);
        if (FLAT) {   // state set while it waited
            if (w != 0 || h != 0 || x != 0 || y != 0) onGeometry();
            onScroll();
            onLook();
            if (hasFlatKids()) queueOrder();
        }
    }
    /** this node's UIView, made real and on screen in its parent (for code that adds its own subviews to it) */
    UIView real() { pinned = true; if (flat) unflatten(); else setupView(); return view; }

    private boolean canFlat() {
        if (!FLAT || pinned || !kids.isEmpty() || wantsTouches() || alpha != 1 || scaleX != 1 || scaleY != 1 || rot != 0 || moves >= 2) return false;
        if (!(kind.equals("label") || kind.equals("image") || kind.equals("view"))) return false;
        if (AXOFF && (text != null && !text.isEmpty() || hint != null)) return false;   // painted text can't be read out: keep it a view
        if (!(parent instanceof INode)) return false;
        INode p = (INode) parent;
        return !p.isScroll() && !(p.view instanceof Scroll);
    }
    private INode par() { return (INode) parent; }
    /** the parent repaints where this flat node was and where it is now */
    private void repaintFlat() {
        INode p = par(); if (p == null || !p.live) return;
        float d = d();
        if (lw > 0 && lh > 0) p.view.setNeedsDisplay(new CGRect(lx / d, ly / d, lw / d, lh / d));
        lx = x; ly = y; lw = w; lh = h;
        if (w > 0 && h > 0) p.view.setNeedsDisplay(new CGRect(x / d, y / d, w / d, h / d));
    }
    /** give a flat node a UIView of its own, in its place among its parent's real children */
    void unflatten() { unflatten(5); }
    void unflatten(int why) {
        if (!flat) return;
        WHY[why]++;
        flat = false;
        INode p = par();
        repaintFlat();
        lw = lh = 0;
        setupView();
        if (p == null) return;
        if (!p.live) p.setupView();
        UIView next = null;
        int i = p.kids.indexOf(this);
        for (int j = i + 1; j < p.kids.size(); j++) { INode k = (INode) p.kids.get(j); if (!k.flat && k.live && k.view.getSuperview() == p.content) { next = k.view; break; } }
        if (next != null) p.content.insertSubviewBelow(view, next); else p.content.addSubview(view);
        onGeometry(); view.setNeedsDisplay();
    }
    // parents whose flat children may now overlap an earlier real sibling; checked once a frame is laid out
    private static final java.util.ArrayList<INode> ORDER = new java.util.ArrayList<INode>();
    private boolean orderQueued;
    private void queueOrder() {
        if (orderQueued) return;
        orderQueued = true; ORDER.add(this);
        if (ORDER.size() == 1) org.robovm.apple.dispatch.DispatchQueue.getMainQueue().async(new Runnable() { public void run() { settle(); } });
    }
    /** after a frame's layout: a flat child under an earlier real sibling it overlaps becomes real, so it draws on top */
    static void settle() {
        AXGEN++;
        if (Droid.perf) {
            int sum = WHY[0] + WHY[1] + WHY[2] + WHY[3] + WHY[4] + WHY[5];
            long t = System.nanoTime();
            if (sum != whySum && t - whyLogged > 1000000000L) { whySum = sum; whyLogged = t; Droid.be.log("perf: flat views " + flats + ", turned real: children " + WHY[0] + ", touches " + WHY[1] + ", fade or turn " + WHY[2] + ", moving " + WHY[3] + ", overlap " + WHY[4] + ", used directly " + WHY[5]); }
        }
        while (!ORDER.isEmpty()) {
            INode p = ORDER.remove(ORDER.size() - 1); p.orderQueued = false;
            if (!p.live) continue;   // not on screen yet: checked when it is
            for (int i = 0; i < p.kids.size(); i++) {
                INode k = (INode) p.kids.get(i);
                if (!k.flat || !k.visible || k.w <= 0 || k.h <= 0) continue;
                for (int j = 0; j < i; j++) {
                    INode r = (INode) p.kids.get(j);
                    if (r.flat || !r.visible || r.w <= 0 || r.h <= 0) continue;
                    if (r.x < k.x + k.w && k.x < r.x + r.w && r.y < k.y + k.h && k.y < r.y + r.h) { k.unflatten(4); break; }
                }
            }
        }
    }
    /** paint this node's flat children into its own view (Android draws children after the parent's own content) */
    void paintFlatKids(CgCanvas c, CGRect dirty) {
        float d = d();
        float dl = (float) dirty.getMinX() * d, dt = (float) dirty.getMinY() * d, dr = (float) dirty.getMaxX() * d, db = (float) dirty.getMaxY() * d;
        for (int i = 0; i < kids.size(); i++) {
            INode k = (INode) kids.get(i);
            if (!k.flat) continue;
            k.lx = k.x; k.ly = k.y; k.lw = k.w; k.lh = k.h; k.painted = true;
            if (!k.visible || k.w <= 0 || k.h <= 0 || k.x >= dr || k.y >= db || k.x + k.w <= dl || k.y + k.h <= dt) continue;
            c.save(); c.translate(k.x, k.y); c.clipRect(0, 0, k.w, k.h);
            Painter.paint(k, c, d, false); if ((k.kind.equals("canvas") || k.kind.equals("surface") || k.ownerDraws) && k.owner != null) drawOwner(k, c, dirty, true);
            c.restore();
        }
    }
    /** the view's own onDraw; in an extension's lab run the first few are counted into the log (what reaches its screen) */
    static int looked;
    static void drawOwner(INode k, CgCanvas c, CGRect dirty, boolean flatKid) {
        if (looked >= 12 || !Ext.inExtension() || !Droid.perf) { k.owner.lab$drawNative(c); return; }
        looked++;
        lab.droid.TeeCanvas t = new lab.droid.TeeCanvas(c);
        String clip = c.clipBox();
        k.owner.lab$drawNative(t);
        Droid.log("droid: draw " + looked + " " + k.owner.getClass().getName().replaceAll(".*\\.", "") + (flatKid ? " (painted in its parent)" : "")
            + " at " + k.x + "," + k.y + " " + k.w + "x" + k.h + " dirty " + dirty + " clip " + clip + ": " + t.n);
    }
    private boolean hasFlatKids() { for (int i = 0; i < kids.size(); i++) if (((INode) kids.get(i)).flat) return true; return false; }
    /** the view's accessibility children, kept for one frame (VoiceOver and the Simulator checks ask element by element):
     *  flat children's text in Android's order, else what UIKit itself would list, the visible subviews */
    static int AXGEN;
    /** painted text couldn't be given to accessibility: text stays in real views from then on */
    static boolean AXOFF, axAsked; private static INode ROOT; private static int axTries;
    static void axFailed(Throwable t) {
        if (AXOFF) return;
        AXOFF = true;
        Droid.be.log("ax: painted text can't be read out (" + t + "); text goes back into its own views");
        StackTraceElement[] st = t.getStackTrace();
        for (int i = 0; i < st.length && i < 8; i++) Droid.be.log("ax:   at " + st[i]);
        if (ROOT != null) ROOT.unflatText();
    }
    private void unflatText() {
        for (int i = 0; i < kids.size(); i++) {
            INode k = (INode) kids.get(i);
            if (k.flat) { if (k.text != null && !k.text.isEmpty() || k.hint != null) k.unflatten(5); }
            else k.unflatText();
        }
    }
    /** a few seconds after the first screen: build every view's accessibility list once, so a problem shows in the log
     *  (and turns painted text back into views) before anyone needs to read the screen */
    static void axCheckLater(INode root) {
        ROOT = root;
        if (!FLAT) return;
        org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(2500, java.util.concurrent.TimeUnit.MILLISECONDS, new Runnable() { public void run() {
            int[] c = new int[2];
            try {
                ROOT.axWalk(c);
                if (c[0] == 0 && ++axTries < 12) { axCheckLater(ROOT); return; }   // the first screen isn't up yet
                Droid.be.log("ax: check ok, " + c[0] + " views hold painted text, " + c[1] + " elements");
            } catch (Throwable t) { axFailed(t); }
        } });
    }
    private void axWalk(int[] c) {
        if (!flat && live && view instanceof Paint) { NSArray<NSObject> a = axList(view); if (a != null) { c[0]++; c[1] += a.size(); } }
        for (int i = 0; i < kids.size(); i++) ((INode) kids.get(i)).axWalk(c);
    }
    private NSArray<NSObject> axCache; private int axGen = -1;
    NSArray<NSObject> axList(UIView self) {
        if (axGen == AXGEN) return axCache;
        axCache = axElements(self); axGen = AXGEN;
        return axCache;
    }
    /** an accessibility element whose container is a plain view. RoboVM's constructor wants the protocol type, and an
     *  init declared on a subclass of ours becomes a callback that calls itself, so: alloc and init by message */
    private static long AX_CLS, SEL_ALLOC, SEL_INIT;
    static UIAccessibilityElement axElement(UIView container) {
        if (AX_CLS == 0) {
            AX_CLS = org.robovm.objc.ObjCClass.getByType(UIAccessibilityElement.class).getHandle();
            SEL_ALLOC = org.robovm.objc.Selector.register("alloc").getHandle();
            SEL_INIT = org.robovm.objc.Selector.register("initWithAccessibilityContainer:").getHandle();
        }
        long h = org.robovm.objc.ObjCRuntime.ptr_objc_msgSend(AX_CLS, SEL_ALLOC);
        h = org.robovm.objc.ObjCRuntime.ptr_objc_msgSend_ptr(h, SEL_INIT, container.getHandle());
        return org.robovm.objc.ObjCObject.toObjCObject(UIAccessibilityElement.class, h, NSObject.FLAG_NO_RETAIN);   // ours from alloc: no extra retain
    }
    /** a view with a virtual accessibility tree (Flutter, Compose, a custom view with ExploreByTouchHelper): its nodes as
     *  elements of this view, read from its AccessibilityNodeProvider, so VoiceOver reads what TalkBack would; null when
     *  the view has none. A double tap reaches the node's place on screen, where the app's own touch handling takes it. */
    private NSArray<NSObject> vCache; private int vGen = -1;
    /** one virtual node as an element: its words (description, text, hint, tooltip), what it does, where it is */
    private static UIAccessibilityElement axOf(android.view.accessibility.AccessibilityNodeInfo n, UIView self, int[] at, float d, android.graphics.Rect r) {
        if (!n.isVisibleToUser()) return null;
        CharSequence t = n.getContentDescription(); if (t == null || t.length() == 0) t = n.getText();
        if ((t == null || t.length() == 0) && n.getHintText() != null) t = n.getHintText();
        if ((t == null || t.length() == 0) && n.getTooltipText() != null) t = n.getTooltipText();   // an icon button's tooltip (Flutter)
        boolean tap = n.isClickable() || n.isCheckable() || n.isEditable();
        if ((t == null || t.length() == 0) && !tap) return null;
        n.getBoundsInScreen(r);
        if (r.width() <= 0 || r.height() <= 0) return null;
        // wholly outside the host view (a closed side menu parked off screen, Shorey): not there for the reader either
        if (at.length > 3 && at[2] > 0 && at[3] > 0 && (r.right <= at[0] || r.bottom <= at[1] || r.left >= at[0] + at[2] || r.top >= at[1] + at[3])) return null;
        UIAccessibilityElement e = axElement(self);
        if (t != null && t.length() > 0) e.setAccessibilityLabel(t.toString());
        long tr = tap && !n.isEditable() ? UIAccessibilityTraits.Button.value() : UIAccessibilityTraits.StaticText.value();
        if (n.isChecked() || n.isSelected()) tr |= UIAccessibilityTraits.Selected.value();
        if (!n.isEnabled()) tr |= UIAccessibilityTraits.NotEnabled.value();
        if (n.isHeading()) tr |= UIAccessibilityTraits.Header.value();
        e.setAccessibilityTraits(new UIAccessibilityTraits(tr));
        CharSequence st = n.getStateDescription(); if (st != null && st.length() > 0) e.setAccessibilityValue(st.toString());
        e.setAccessibilityFrameInContainerSpace(new CGRect((r.left - at[0]) / d, (r.top - at[1]) / d, r.width() / d, r.height() / d));
        return e;
    }
    /** the view's accessibility is a virtual tree of nodes (not the view itself) */
    boolean hasVirtualTree(UIView self) {
        if (owner == null || owner.getAccessibilityNodeProvider() == null) return false;
        try { return virtualAx(self) != null; } catch (Throwable t) { return false; }
    }
    NSArray<NSObject> virtualAx(UIView self) {
        View o = owner;
        android.view.accessibility.AccessibilityNodeProvider p = o == null ? null : o.getAccessibilityNodeProvider();
        if (p == null) return null;
        if (vGen == AXGEN) return vCache;
        android.view.accessibility.AccessibilityNodeInfo root = p.createAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeProvider.HOST_VIEW_ID);
        // a provider with no virtual nodes (React Native's and ExploreByTouchHelper's on ordinary views): the view's own text
        if (root == null || root.lab$virtualChildren().isEmpty()) { vCache = null; vGen = AXGEN; return null; }
        int[] xy = new int[2]; o.getLocationOnScreen(xy);
        int[] at = { xy[0], xy[1], o.getWidth(), o.getHeight() };   // where the host is, and its size, in screen pixels
        NSMutableArray<NSObject> a = new NSMutableArray<NSObject>();
        java.util.HashSet<Integer> seen = new java.util.HashSet<Integer>();
        float d = d(); android.graphics.Rect r = new android.graphics.Rect();
        // depth first, in the app's own order (what TalkBack's swipes follow)
        java.util.ArrayDeque<Integer> stack = new java.util.ArrayDeque<Integer>();
        java.util.List<Integer> top = root.lab$virtualChildren();
        for (int i = top.size() - 1; i >= 0; i--) stack.push(top.get(i));
        UIAccessibilityElement re = axOf(root, self, at, d, r);   // the host's own text, if it has one (a text with links)
        if (re != null) a.add(re);
        while (!stack.isEmpty() && a.size() < 600) {
            int id = stack.pop(); if (!seen.add(id)) continue;
            android.view.accessibility.AccessibilityNodeInfo n = p.createAccessibilityNodeInfo(id);
            if (n == null) continue;
            java.util.List<Integer> kids = n.lab$virtualChildren();
            for (int i = kids.size() - 1; i >= 0; i--) stack.push(kids.get(i));
            UIAccessibilityElement e = axOf(n, self, at, d, r);
            if (e != null) a.add(e);
        }
        vCache = a; vGen = AXGEN;
        return a;
    }
    /** VoiceOver and the lab's Simulator checks see flat children's text as elements of this view */
    NSArray<NSObject> axElements(UIView self) {
        boolean any = false;
        for (int i = 0; i < kids.size(); i++) { INode k = (INode) kids.get(i); if (k.flat && k.axText() != null) { any = true; break; } }
        if (!any) return null;
        NSMutableArray<NSObject> a = new NSMutableArray<NSObject>();
        float d = d();
        java.util.HashSet<UIView> seen = new java.util.HashSet<UIView>();
        for (int i = 0; i < kids.size(); i++) {
            INode k = (INode) kids.get(i);
            if (k.flat) {
                String t = k.axText();
                if (t == null) continue;
                if (k.ax == null) { k.ax = axElement(self); k.ax.setAccessibilityTraits(k.kind.equals("image") ? UIAccessibilityTraits.Image : UIAccessibilityTraits.StaticText); }
                k.ax.setAccessibilityLabel(t);
                k.ax.setAccessibilityFrameInContainerSpace(new CGRect(k.x / d, k.y / d, k.w / d, k.h / d));
                a.add(k.ax);
            } else if (k.live && k.view.getSuperview() == content) { a.add(k.view); seen.add(k.view); }
        }
        for (UIView v : content.getSubviews()) if (!seen.contains(v)) a.add(v);   // text fields, GL layers and the like
        return a;
    }
    /** a tappable group the app named itself (a tab: icon and title under one description) is one button to the screen
     *  reader, as Android's TalkBack treats it; a touch anywhere on it finds it */
    boolean described() { return owner != null && owner.getContentDescription() != null && owner.getContentDescription().length() > 0; }
    private String axText() {
        if (!visible || w <= 0 || h <= 0) return null;
        if (text != null && !text.isEmpty()) return text;
        if (hint != null) return hint;
        // a painted picture the app described (android:contentDescription): the screen reader reads that, as TalkBack does
        CharSequence cd = owner == null ? null : owner.getContentDescription();
        return cd != null && cd.length() > 0 ? cd.toString() : null;
    }

    private boolean nativeField() { return field != null || area != null; }
    private boolean lazyEdit() { return kind.equals("edit") && field == null && area == null; }
    private void ensureField() {
        AXGEN++;
        if (!lazyEdit()) return;
        long t0 = Droid.perf ? System.nanoTime() : 0;
        makeField();
        view.setNeedsDisplay();   // the painted text gives way to the field's own
        if (Droid.perf && System.nanoTime() - t0 > 20000000L) Droid.be.log("perf: native text field made in " + (System.nanoTime() - t0) / 1000000 + " ms");
    }

    /** once, a few seconds after the first screen is drawn: let UIKit load its text input system while nothing waits */
    // UITextField's first use loads the keyboard and text-input system (0.1 to 7 s, Simulator runs): done once the
    // app's first screen is drawn and has stood for 2 s, never in front of it (AntennaPod, Dec 22: the warm-up ran after
    // the first layout but before the first frame, and the first screen waited 7 s for it)
    private static long warmSeen; private static boolean warmBound;
    static void warmTextInput(final UIWindow w) {
        if (!warmBound) {   // the Java side's binding of UITextField (0.9 s of reflection on the main thread, Dec 28) goes first, off it
            warmBound = true;
            Thread t = new Thread(new Runnable() { public void run() {
                try { Class.forName("org.robovm.apple.uikit.UITextField", true, INode.class.getClassLoader()); Class.forName("org.robovm.apple.uikit.UITextView", true, INode.class.getClassLoader()); }
                catch (Throwable e) { }
            } }, "text-input-bind");
            t.setDaemon(true); t.start();
        }
        org.robovm.apple.dispatch.DispatchQueue.getMainQueue().after(warmSeen == 0 ? 3000 : 1000, java.util.concurrent.TimeUnit.MILLISECONDS, new Runnable() { public void run() {
            if (lab.droid.Frames.count == 0) { warmTextInput(w); return; }   // nothing drawn yet: try again later
            if (warmSeen == 0) warmSeen = System.currentTimeMillis();
            if (System.currentTimeMillis() - warmSeen < 2000) { warmTextInput(w); return; }
            long t0 = System.nanoTime();
            try {
                UITextField f = new UITextField(new CGRect(-100, -100, 10, 10));
                f.setAlpha(0.01);
                w.addSubview(f); f.layoutIfNeeded(); f.removeFromSuperview();
            } catch (Throwable e) { Droid.log("text input warm-up: " + e); }
            if (Droid.perf) Droid.log("perf: text input warmed in " + (System.nanoTime() - t0) / 1000000 + " ms");
            Droid.mark("text input warmed");
        } });
    }
    @Override public NWeb lab$web() { return web; }

    private float d() { return be.density(); }
    private CGRect pt(float x, float y, float w, float h) { float d = d(); return new CGRect(x / d, y / d, w / d, h / d); }

    private boolean xf, shownHidden; private float shownAlpha = 1;   // what UIKit has now, so unchanged values cost no call
    @Override protected void onFrame() {
        if (flat) {
            if (painted && lw > 0 && w == lw && h == lh && (x != lx || y != ly)) { painted = false; if (++moves >= 2) { unflatten(3); return; } }
            repaintFlat(); par().queueOrder(); return;
        }
        if (!live) return;
        if (FLAT && parent instanceof INode && ((INode) parent).hasFlatKids()) ((INode) parent).queueOrder();
        if (!xf) view.setFrame(pt(x, y, w, h));
        else { CGAffineTransform t = view.getTransform(); view.setTransform(CGAffineTransform.Identity()); view.setFrame(pt(x, y, w, h)); view.setTransform(t); }
        if (nativeField()) layoutField();
    }
    @Override protected void onChildAdded(Node c) {
        AXGEN++;
        INode k = (INode) c;
        k.rebuild();
        if (!FLAT) { content.addSubview(k.view); return; }
        if (flat) unflatten(0);   // a parent is never flat
        k.moves = 0;
        if (k.canFlat()) { k.flat = true; flats++; k.lw = k.lh = 0; k.repaintFlat(); queueOrder(); return; }
        k.setupView();
        UIView next = null;   // in Android's order among the real children (a view put back by unflatten may sit later)
        for (int j = kids.indexOf(k) + 1; j < kids.size(); j++) { INode n = (INode) kids.get(j); if (!n.flat && n.live && n.view.getSuperview() == content) { next = n.view; break; } }
        if (next != null) content.insertSubviewBelow(k.view, next); else content.addSubview(k.view);
        if (hasFlatKids()) queueOrder();
    }
    @Override protected void onChildInserted(Node c, Node before) {
        if (FLAT) { onChildAdded(c); return; }   // flat: onChildAdded already places it by Android's order
        ((INode) c).rebuild();
        UIView b = ((INode) before).view;
        if (b.getSuperview() == content) content.insertSubviewBelow(((INode) c).view, b); else content.addSubview(((INode) c).view);
    }
    @Override protected void onChildRemoved(Node c) {
        AXGEN++;
        INode k = (INode) c;
        if (k.flat) { k.flat = false; if (live && k.lw > 0 && k.lh > 0) { float d = d(); view.setNeedsDisplay(new CGRect(k.lx / d, k.ly / d, k.lw / d, k.lh / d)); } k.lw = k.lh = 0; return; }
        k.view.removeFromSuperview();
        k.releaseLater();
    }
    // ---- views taken off screen for good ----
    // A UIView made by Java is kept by MobiVM for as long as UIKit holds it, and with it its node, the Android view and
    // that view's activity. A subtree taken out of the window still holds its own subviews, so a closed screen, a
    // dismissed dialog or a replaced fragment never left memory (Life Check, Dec 29: 800 closed screens and 480,000
    // views after 45 minutes, 2.9 GB). Two seconds after a node leaves its parent, if it is still out, its subtree lets
    // go of its subviews; put back later, it gets them again in Android's order.
    private boolean released, releaseQueued;
    private void releaseLater() {
        if (releaseQueued) return; releaseQueued = true;
        be.post(new Runnable() { public void run() {
            releaseQueued = false;
            if (parent == null && !released && this_() != be.root) release();
        } }, 2000);
    }
    private INode this_() { return this; }
    // A closed screen's UIViews that UIKit or MobiVM still holds (MobiVM keeps a Java-made view's Java side while UIKit
    // retains it: AntennaPod's settings screen stayed through a text field's view, Dec 29) point at an empty, hidden node
    // from 3 s after the screen closed, so they no longer hold the screen
    private static INode DEAD;
    /** what a view draws once its node is gone: nothing */
    static INode dead() { if (DEAD == null) { DEAD = new INode((IosBackend) Droid.be, "view", null); DEAD.visible = false; } return DEAD; }
    static int releases, rebuilds;   // (Leaks' look)
    /** Leaks' look at a closed screen's views: how many are in a superview, kept by MobiVM, released (main thread) */
    static String probe(Object activity) {
        android.view.View d = ((android.app.Activity) activity).getWindow().getDecorView();
        INode root = (INode) d.nv();
        int[] c = new int[6];   // nodes, real views in a superview, views MobiVM keeps, released, scroll delegates kept, top has parent
        java.lang.reflect.Method kept = null;
        String why = "";
        try { Class<?> h = Class.forName("org.robovm.objc.ObjCObject$ObjectOwnershipHelper"); kept = h.getDeclaredMethod("isObjectRetained", org.robovm.objc.ObjCObject.class); kept.setAccessible(true); } catch (Throwable t) { why = " (MobiVM check unavailable: " + t + ")"; }
        walk(root, c, kept);
        UIView top = root.view.getSuperview();
        return "nodes " + c[0] + ", views still in a superview " + c[1] + ", views MobiVM keeps " + c[2] + ", released " + c[3] + ", scroll delegates kept " + c[4]
            + ", its top view in " + (top == null ? "nothing" : top.getClass().getSimpleName()) + ", top node has parent " + (root.parent != null)
            + ", releases " + releases + ", rebuilds " + rebuilds + why;
    }
    private static void walk(INode n, int[] c, java.lang.reflect.Method kept) {
        c[0]++;
        if (!n.flat && n.view.getSuperview() != null) c[1]++;
        try { if (kept != null && (Boolean) kept.invoke(null, n.view)) c[2]++; } catch (Throwable t) { }
        if (n.released) c[3]++;
        if (n.view instanceof UIScrollView) try { Object del = ((UIScrollView) n.view).getDelegate(); if (kept != null && del instanceof org.robovm.objc.ObjCObject && (Boolean) kept.invoke(null, del)) c[4]++; } catch (Throwable t) { }
        for (Object k : n.kids) walk((INode) k, c, kept);
    }
    private void release() {
        releases++;
        released = true;
        for (int i = 0; i < kids.size(); i++) {
            INode k = (INode) kids.get(i);
            k.release();
            if (!k.flat && k.view.getSuperview() == content) k.view.removeFromSuperview();
        }
    }
    /** a released subtree back in a parent: its subviews again, in Android's order */
    private void rebuild() {
        if (!released) return;
        rebuilds++;
        released = false;
        for (int i = 0; i < kids.size(); i++) {
            INode k = (INode) kids.get(i);
            k.rebuild();
            if (!k.flat && k.live && k.view.getSuperview() != content) content.addSubview(k.view);
        }
        if (live) view.setNeedsDisplay();
    }
    @Override protected void onLook() {
        if (flat && AXOFF && (text != null && !text.isEmpty() || hint != null)) { unflatten(5); return; }   // text came later: it must be readable
        if (flat) { INode p = par(); if (p != null && p.live && w > 0 && h > 0) { float d = d(); p.view.setNeedsDisplay(new CGRect(x / d, y / d, w / d, h / d)); } return; }
        if (!live) return;
        if (!(view instanceof Scroll)) view.setNeedsDisplay(); else scrollLook();
    }
    @Override protected void onGeometry() {
        if (flat) { if (alpha != 1 || scaleX != 1 || scaleY != 1 || rot != 0) unflatten(2); else { repaintFlat(); par().queueOrder(); } return; }
        if (!live) return;
        if (shownHidden == visible) { view.setHidden(!visible); shownHidden = !visible; }
        if (shownAlpha != alpha) { view.setAlpha(alpha); shownAlpha = alpha; }
        CGRect f = pt(x, y, w, h);
        if (xf) view.setTransform(CGAffineTransform.Identity());
        view.setFrame(f);
        xf = scaleX != 1 || scaleY != 1 || rot != 0;
        if (xf) view.setTransform(CGAffineTransform.createRotation(Math.toRadians(rot)).scale(scaleX, scaleY));
    }
    @Override protected void onScroll() {
        if (!(view instanceof Scroll) || !live) return;
        Scroll s = (Scroll) view; float d = d();
        s.setContentSize(new CGSize(Math.max(cw, w) / d, Math.max(ch, h) / d));
        if (!s.userScrolling) s.setContentOffset(new CGPoint(sx / d, sy / d), false);
    }
    @Override protected void onInput() { if (field != null || area != null) styleField(); }
    @Override protected void onHandlers() { if (flat && wantsTouches()) unflatten(1); }

    /** scroll views can't draw under their content with drawRect: use the layer for colour, corners and border */
    private void scrollLook() {
        CALayerHelper.apply(view, bg, d());
    }

    // ---- text fields: real UIKit editing, styled like Android's EditText ----
    private boolean multiline() { return (inputType & 0x20000) != 0 || (owner instanceof android.widget.TextView && ((android.widget.TextView) owner).getMaxLines() > 1 && (inputType & 0xF) == 1 && (inputType & 0x20000) != 0); }
    private void makeField() {
        if (multiline()) {
            area = new UITextView(); area.setBackgroundColor(UIColor.clear()); area.setTextContainerInset(UIEdgeInsets.Zero()); area.getTextContainer().setLineFragmentPadding(0);
            area.setDelegate(new AreaWatch(this));
            view.addSubview(area);
        } else {
            field = new UITextField(); field.setBorderStyle(UITextBorderStyle.None);
            FieldWatch fw = new FieldWatch(this);
            field.addOnEditingChangedListener(fw);
            field.setDelegate(fw);
            view.addSubview(field);
        }
        styleField();
    }
    private void layoutField() {
        float d = d();
        CGRect r = new CGRect(padL() / d, padT() / d, Math.max(1, w - padL() - padR()) / d, Math.max(1, h - padT() - padB()) / d);
        if (field != null) field.setFrame(r); else area.setFrame(r);
    }
    private void styleField() {
        UIFont f = CgCanvas.font(size, font, d());
        UIColor c = CgCanvas.ui(color);
        String t = text == null ? "" : text;
        int hg = gravity & 0x07;
        NSTextAlignment al = hg == 1 ? NSTextAlignment.Center : hg == 5 ? NSTextAlignment.Right : NSTextAlignment.Left;
        if (field != null) {
            field.setFont(f); field.setTextColor(c); field.setTextAlignment(al); field.setEnabled(enabled); field.setTintColor(CgCanvas.ui(tint));
            if (!t.equals(field.getText())) field.setText(t);
            if (hint != null) field.setAttributedPlaceholder(CgCanvas.str(hint, size, font, hintColor == 0 ? 0x61000000 : hintColor, d()));
            int cls = inputType & 0xF, var = inputType & 0xFF0;
            field.setKeyboardType(cls == 2 ? ((inputType & 0x2000) != 0 ? UIKeyboardType.DecimalPad : UIKeyboardType.NumberPad) : cls == 3 ? UIKeyboardType.PhonePad
                : var == 0x20 ? UIKeyboardType.EmailAddress : var == 0x10 ? UIKeyboardType.URL : UIKeyboardType.Default);
            field.setSecureTextEntry(var == 0x80 || var == 0xE0 || var == 0x90 || (cls == 2 && var == 0x10));
            field.setAutocorrectionType((inputType & 0x80000) != 0 || var == 0x80 || var == 0x20 ? UITextAutocorrectionType.No : UITextAutocorrectionType.Default);
            field.setAutocapitalizationType((inputType & 0x1000) != 0 ? UITextAutocapitalizationType.AllCharacters : (inputType & 0x2000) != 0 && cls == 1 ? UITextAutocapitalizationType.Words
                : (inputType & 0x4000) != 0 ? UITextAutocapitalizationType.Sentences : UITextAutocapitalizationType.None);
        } else {
            area.setFont(f); area.setTextColor(c); area.setTextAlignment(al); area.setEditable(enabled); area.setTintColor(CgCanvas.ui(tint));
            if (!t.equals(area.getText())) area.setText(t);
        }
        layoutField();
        view.setNeedsDisplay();
    }
    /** the app asked for focus: the field may not exist or be on screen yet, so try again a few frames later */
    @Override public void focusField() { focusTry(0); }
    private void focusTry(final int n) {
        if ((field != null || area != null) && view.getWindow() != null) { focus(); return; }
        if (n >= 10) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() { public void run() { focusTry(n + 1); } }, 50);
    }
    void focus() {
        long t0 = Droid.perf ? System.nanoTime() : 0;
        if (field != null) field.becomeFirstResponder(); else if (area != null) area.becomeFirstResponder();
        if (Droid.perf && System.nanoTime() - t0 > 20000000L) Droid.be.log("perf: keyboard focus took " + (System.nanoTime() - t0) / 1000000 + " ms");
    }

    // ---- touches, the Android way ----
    boolean wantsTouches() { return sink != null || onTap != null || onLong != null || isToggle() || kind.equals("seek") || lazyEdit(); }

    float[] loc(NSSet<UITouch> touches) {
        UITouch t = touches.getValues().iterator().next();
        CGPoint p = t.getLocationInView(view); float d = d();
        return new float[] { (float) p.getX() * d, (float) p.getY() * d };
    }
    private int pressGen; private boolean longFired;

    private INode fwd;   // the ancestor that took a gesture this view turned down

    // several fingers on one view: Android's events carry all of them (Fingers), UIKit reports each on its own. A finger on
    // another view is that view's own gesture, on both (Android splits them too).
    private lab.droid.Fingers fg;
    boolean busy() { return fg != null && fg.count() > 0; }
    /** touchesBegan: the first finger starts a gesture, any other joins it */
    void began(NSSet<UITouch> touches, UIEvent e) {
        INode has = fwd != null ? fwd : this;
        if (has.busy()) has.stillDown(e);
        if (has.busy()) { has.more(touches); return; }
        began(touches);
        if (touches.size() > 1) { has = fwd != null ? fwd : this; if (has.busy()) has.more(touches); }
    }
    /** a finger whose end was never reported mustn't make the next tap look like a second finger */
    private void stillDown(UIEvent e) {
        NSSet<UITouch> all = e == null ? null : e.getAllTouches(); if (all == null) return;
        long[] k = new long[all.size()]; int n = 0;
        for (UITouch t : all.getValues()) { UITouchPhase ph = t.getPhase(); if (n < k.length && ph != UITouchPhase.Ended && ph != UITouchPhase.Cancelled) k[n++] = t.getHandle(); }
        fg.keep(java.util.Arrays.copyOf(k, n));
    }
    private void more(NSSet<UITouch> touches) {
        if (!enabled) return;
        float d = d();
        for (UITouch t : touches.getValues()) {
            CGPoint p = t.getLocationInView(view); int i = fg.down(t.getHandle(), (float) p.getX() * d, (float) p.getY() * d);
            if (i >= 0) { cancelLong(); fg.send(sink, lab.droid.Fingers.POINTER_DOWN, i); }
        }
    }

    private static final java.util.List<INode> DECLINED = new java.util.ArrayList<INode>();
    private static int beganDepth;
    void began(NSSet<UITouch> touches) {
        if (beganDepth == 0) { DECLINED.clear(); if (Health.on) Health.touch(touches.any()); }
        beganDepth++;
        try { began0(touches); } finally { beganDepth--; }
    }
    /** the view under this one at the touch (a drawing overlay that turned the touch down, over the keys of a keyboard):
     *  as Android offers a touch to the views below before the parent */
    private INode below(NSSet<UITouch> touches) {
        UIWindow w = view.getWindow(); if (w == null) return null;
        DECLINED.add(this);
        for (INode d : DECLINED) d.view.setUserInteractionEnabled(false);
        UIView h;
        try { h = w.hitTest(touches.getValues().iterator().next().getLocationInView(w), null); }
        finally { for (INode d : DECLINED) d.view.setUserInteractionEnabled(true); }
        for (UIView v = h; v != null; v = v.getSuperview()) {
            INode n = v instanceof Paint ? ((Paint) v).n() : v instanceof Scroll ? ((Scroll) v).n() : null;
            if (n == null) continue;
            for (Node a = parent; a != null; a = a.parent) if (a == n) return null;   // an ancestor: the parents' turn, below
            return n.wantsTouches() && n.enabled && !DECLINED.contains(n) ? n : null;
        }
        return null;
    }
    private void began0(NSSet<UITouch> touches) {
        fwd = null;
        if (beganDepth == 1) { long now = System.nanoTime(); lab.droid.Widgets.touchedAt = now; if (Ext.inExtension()) lab.droid.Ime.touchedAt = now; }
        if (!enabled) return;
        float[] p = loc(touches);
        if (sink != null || fg != null) { if (fg == null) fg = new lab.droid.Fingers(); fg.clear(); fg.down(touches.getValues().iterator().next().getHandle(), p[0], p[1]); }
        boolean took = sink != null && sink.touch(0, p[0], p[1]);
        if (Droid.perf) Droid.log("perf: touch on " + (owner == null ? "?" : owner.getClass().getName()) + (sink == null ? ", which has no touch handler" : took ? ", which took it" : ", which turned it down"));
        if (sink != null && !took && onTap == null && onLong == null && !isToggle() && !kind.equals("seek") && !lazyEdit()) {
            fg.clear();   // not this view's gesture
            INode under = below(touches);
            if (under != null) { fwd = under; under.began(touches); return; }
            // Android: a view that doesn't take the press passes it to its parent (a progress ring over a button, say)
            for (Node a = parent; a != null; a = a.parent) {
                INode n = (INode) a;
                if (n.wantsTouches() && n.enabled) { fwd = n; n.began(touches); return; }
            }
            return;
        }
        if (kind.equals("seek")) seekTo(p[0]);
        pressed = true; longFired = false; onLook();
        if (onLong != null) {
            final int gen = ++pressGen;
            be.post(new Runnable() {
                public void run() { if (gen == pressGen && pressed && onLong != null) { longFired = true; pressed = false; onLook(); be.guard(onLong); } }
            }, 500);
        }
    }
    void moved(NSSet<UITouch> touches) {
        if (fwd != null) { fwd.moved(touches); return; }
        if (!enabled) return;
        float[] p = loc(touches);
        if (sink != null) {
            if (!busy()) sink.touch(2, p[0], p[1]);
            else {
                if (fg.count() == 1) fg.move(touches.getValues().iterator().next().getHandle(), p[0], p[1]);
                else for (UITouch t : touches.getValues()) { CGPoint q = t.getLocationInView(view); fg.move(t.getHandle(), (float) q.getX() * d(), (float) q.getY() * d()); }
                fg.send(sink, 2, 0);
            }
        }
        if (kind.equals("seek")) seekTo(p[0]);
        if (pressed && (p[0] < -8 * d() || p[1] < -8 * d() || p[0] > w + 8 * d() || p[1] > h + 8 * d())) { pressed = false; cancelLong(); onLook(); }
    }
    void ended(NSSet<UITouch> touches, boolean cancelled) {
        if (fwd != null) { INode f = fwd; f.ended(touches, cancelled); if (!f.busy()) fwd = null; return; }
        if (busy() && fg.count() > 1 && !cancelled) {   // a finger lifts while others stay: POINTER_UP
            float d = d(); boolean last = false;
            for (UITouch t : touches.getValues()) {
                CGPoint q = t.getLocationInView(view); long k = t.getHandle();
                if (!fg.move(k, (float) q.getX() * d, (float) q.getY() * d)) continue;
                if (fg.count() == 1) { last = true; break; }
                if (enabled) fg.send(sink, lab.droid.Fingers.POINTER_UP, fg.index(k));
                fg.lift(k);
            }
            if (!last) return;
        }
        if (!Droid.perf) { ended0(touches, cancelled); return; }
        if (!cancelled) IosPerf.tap(IosPerf.label(owner));
        long t = System.nanoTime(); ended0(touches, cancelled); Droid.perfPosted += System.nanoTime() - t;   // the tap's own app code
    }
    private void ended0(NSSet<UITouch> touches, boolean cancelled) {
        boolean wasPressed = pressed; pressed = false; cancelLong(); onLook();
        if (!enabled) { if (fg != null) fg.clear(); return; }
        float[] p = loc(touches);
        if (sink != null) {
            if (!busy()) sink.touch(cancelled ? 3 : 1, p[0], p[1]);
            else { if (fg.count() == 1) fg.move(touches.getValues().iterator().next().getHandle(), p[0], p[1]); fg.send(sink, cancelled ? 3 : 1, 0); }
        }
        if (fg != null) fg.clear();
        if (cancelled || !wasPressed || longFired) return;
        be.hideKeyboardUnlessField(this);
        if (isToggle()) { userToggle(); return; }
        if (lazyEdit() && enabled) ensureField();
        if (nativeField()) { focus(); }
        if (onTap != null) be.guard(onTap);
    }
    private void cancelLong() { pressGen++; }
    private void seekTo(float px) {
        float l = padL(), len = Math.max(1, w - padL() - padR());
        int v = Math.round(Math.max(0, Math.min(1, (px - l) / len)) * max);
        if (v != progress) { progress = v; onLook(); if (onChange != null) be.guard(onChange); }
    }

    /** the painted view */
    static final class Paint extends UIView {
        // weak: UIKit can keep a closed screen's view, MobiVM then keeps its Java side, and a strong node kept the whole screen
        private final java.lang.ref.WeakReference<INode> ref;
        Paint(INode n) { super(new CGRect(0, 0, 1, 1)); ref = new java.lang.ref.WeakReference<INode>(n); }
        INode n() { INode x = ref.get(); return x != null ? x : dead(); }
        @Override public void draw(CGRect rect) { INode n = n();
            if (Droid.perf) {
                long t = System.nanoTime(); draw0(rect); long dt = System.nanoTime() - t; Droid.perfDraw += dt; Droid.perfDraws++;
                if (dt > 100000000L) Droid.be.log("perf: slow draw " + dt / 1000000 + " ms in " + (n.owner == null ? n.kind : n.owner.getClass().getName() + "#" + Integer.toHexString(n.owner.getId())) + " " + n.w + "x" + n.h);   // lab runs only
            }
            else draw0(rect);
        }
        private void draw0(CGRect rect) { INode n = n();
            // a Java error inside drawRect goes nowhere (UIKit drops it and the rest of the view stays undrawn): report it
            try { draw1(rect); } catch (Throwable t) { Droid.report("drawing " + (n.owner == null ? n.kind : n.owner.getClass().getName()), t); }
        }
        private void draw1(CGRect rect) { INode n = n();
            CGContext g = UIGraphics.getCurrentContext();
            if (g == null || !n.visible) return;
            CgCanvas c = new CgCanvas(g, n.d());
            boolean nativeText = n.field != null || n.area != null;
            Painter.paint(n, c, n.d(), nativeText);
            if (n.pressed && n.onTap != null && !n.isToggle()) c.rect(0, 0, n.w, n.h, n.bg != null ? n.bg.radius : 0, 0x1F000000, 0, 0);  // Android's press ripple, simplified
            if ((n.kind.equals("canvas") || n.kind.equals("surface") || n.ownerDraws) && n.owner != null) drawOwner(n, c, rect, false);
            if (FLAT) n.paintFlatKids(c, rect);
        }
        // accessibility: VoiceOver, and the lab's Simulator checks (AXe reads these), see the Android text
        // a view lying wholly outside the window (a pager's next and last pages) is hidden from the screen reader, as
        // TalkBack skips what isn't visible to the user; inside a scroll view it stays, as VoiceOver scrolls to it
        @org.robovm.objc.annotation.Method(selector = "accessibilityElementsHidden")
        public boolean lab$axHidden() {
            try {
                UIWindow w = getWindow(); if (w == null) return false;
                CGRect r = convertRectToView(getBounds(), w), b = w.getBounds();
                if (r.getMaxX() > b.getMinX() && r.getMinX() < b.getMaxX() && r.getMaxY() > b.getMinY() && r.getMinY() < b.getMaxY()) return false;
                for (UIView v = getSuperview(); v != null; v = v.getSuperview()) if (v instanceof UIScrollView) return false;
                return true;
            } catch (Throwable t) { return false; }
        }
        // the box VoiceOver outlines: cut to the parents, as Android cuts a view to its parent (clipChildren) and TalkBack
        // outlines only what shows (AntennaPod's 80 pt tab buttons sit in a 64 pt bar, and ran past the iPhone SE's edge)
        // @ByVal: without it MobiVM handed the box back as a pointer, and on Intel Simulators (where a CGRect comes back
        // through a hidden first argument) it read that argument as the view itself, so the first accessibility read ended the app
        @org.robovm.objc.annotation.Method(selector = "accessibilityFrame")
        public @org.robovm.rt.bro.annotation.ByVal CGRect lab$axFrame() {
            CGRect r = getBounds();
            try {
                for (UIView v = getSuperview(); v != null && !(v instanceof UIScrollView); v = v.getSuperview()) {
                    CGRect c = r.intersection(v.convertRectToView(v.getBounds(), this));
                    if (c.isNull() || c.isEmpty()) { r = getBounds(); break; }   // wholly outside: leave the whole box
                    r = c;
                }
            } catch (Throwable t) { r = getBounds(); }
            return UIAccessibilityGlobals.convertFrameToScreenCoordinates(r, this);
        }
        @org.robovm.objc.annotation.Method(selector = "isAccessibilityElement")
        public boolean lab$isAxElement() { INode n = n(); return !n.hasVirtualTree(this) && n.visible && ((n.text != null && !n.text.isEmpty()) || (n.hint != null && n.field == null && n.area == null) || n.isToggle() || n.onTap != null && (n.kids.isEmpty() || n.described())) && n.field == null && n.area == null; }
        // flat children's text as elements of this view; null keeps UIKit's own answer (its subviews)
        @org.robovm.objc.annotation.Method(selector = "accessibilityElements")
        public NSArray<NSObject> lab$axElements() { INode n = n();
            try { NSArray<NSObject> v = n.virtualAx(this); if (v != null) return v; } catch (Throwable t) { axFailed(t); }
            if (!FLAT || AXOFF) return null;
            try {
                NSArray<NSObject> a = n.axList(this);
                if (!axAsked && a != null) { axAsked = true; Droid.be.log("ax: first ask from accessibility, " + a.size() + " elements"); }
                return a;
            } catch (Throwable t) { axFailed(t); return null; }
        }
        @org.robovm.objc.annotation.Method(selector = "accessibilityLabel")
        public String lab$axLabel() { INode n = n();
            String t = n.text != null && !n.text.isEmpty() ? n.text : n.hint;
            if (t == null && n.owner != null && n.owner.getContentDescription() != null) t = n.owner.getContentDescription().toString();
            return t;
        }
        @org.robovm.objc.annotation.Method(selector = "accessibilityValue")
        public String lab$axValue() { INode n = n(); return n.isToggle() ? (n.checked ? "1" : "0") : n.kind.equals("seek") ? String.valueOf(n.progress) : null; }
        @org.robovm.objc.annotation.Method(selector = "accessibilityTraits")
        public long lab$axTraits() { INode n = n();
            long t = (n.onTap != null || n.isToggle() ? UIAccessibilityTraits.Button.value() : UIAccessibilityTraits.StaticText.value());
            if (n.isToggle() && n.checked) t |= UIAccessibilityTraits.Selected.value();
            if (!n.enabled) t |= UIAccessibilityTraits.NotEnabled.value();
            return t;
        }
        @Override public UIView hitTest(CGPoint p, UIEvent e) { INode n = n();
            UIView v = super.hitTest(p, e);
            // views with nothing to do with touches let them through to whatever handles them underneath (Android bubbling)
            if (v == this && !n.wantsTouches() && n.field == null && n.area == null) return null;
            return v;
        }
        @Override public void touchesBegan(NSSet<UITouch> t, UIEvent e) { INode n = n(); if (n.wantsTouches()) n.began(t, e); else super.touchesBegan(t, e); }
        @Override public void touchesMoved(NSSet<UITouch> t, UIEvent e) { INode n = n(); lab.droid.Widgets.touchedAt = System.nanoTime(); if (n.wantsTouches()) n.moved(t); else super.touchesMoved(t, e); }
        @Override public void touchesEnded(NSSet<UITouch> t, UIEvent e) { INode n = n(); lab.droid.Widgets.touchedAt = System.nanoTime(); if (n.wantsTouches()) n.ended(t, false); else super.touchesEnded(t, e); }
        @Override public void touchesCancelled(NSSet<UITouch> t, UIEvent e) { INode n = n(); if (n.wantsTouches()) n.ended(t, true); else super.touchesCancelled(t, e); }
    }

    // UIKit delegates and control targets made in Java are kept by MobiVM for as long as the object they serve lives,
    // and that object lives as long as they can reach its Java side: a delegate that held its node held the whole screen
    // for good (every list and scroll view, so every closed screen with one, Dec 29). So they hold the node weakly;
    // the node itself lives as long as its Android view.
    static final class ScrollWatch extends UIScrollViewDelegateAdapter {
        private final java.lang.ref.WeakReference<INode> ref;
        ScrollWatch(INode n) { ref = new java.lang.ref.WeakReference<INode>(n); }
        private static void user(UIScrollView s, boolean on) { if (s instanceof Scroll) ((Scroll) s).userScrolling = on; }
        @Override public void willBeginDragging(UIScrollView s) { user(s, true); INode n = ref.get(); if (n != null) n.be.hideKeyboard(); }
        @Override public void didEndDecelerating(UIScrollView s) { user(s, false); }
        @Override public void didEndDragging(UIScrollView s, boolean decelerate) { if (!decelerate) user(s, false); }
        @Override public void didScroll(UIScrollView s) {
            INode n = ref.get(); if (n == null) return;
            float d = n.d(); CGPoint o = s.getContentOffset();
            n.sx = Math.round((float) o.getX() * d); n.sy = Math.round((float) o.getY() * d);
            if (n.owner != null) n.owner.lab$nativeScrolled(n.sx, n.sy);
        }
    }
    static final class AreaWatch extends UITextViewDelegateAdapter {
        private final java.lang.ref.WeakReference<INode> ref;
        AreaWatch(INode n) { ref = new java.lang.ref.WeakReference<INode>(n); }
        @Override public void didChange(UITextView tv) { INode n = ref.get(); if (n == null) return; n.text = tv.getText(); if (n.onChange != null) n.onChange.run(); }
        @Override public void didBeginEditing(UITextView tv) { INode n = ref.get(); if (n != null && n.owner != null) n.owner.lab$nativeFocused(); }
    }
    static final class FieldWatch extends UITextFieldDelegateAdapter implements UIControl.OnEditingChangedListener {
        private final java.lang.ref.WeakReference<INode> ref;
        FieldWatch(INode n) { ref = new java.lang.ref.WeakReference<INode>(n); }
        @Override public void onEditingChanged(UIControl c) { INode n = ref.get(); if (n == null) return; n.text = ((UITextField) c).getText(); if (n.onChange != null) n.onChange.run(); }
        @Override public void didBeginEditing(UITextField tf) { INode n = ref.get(); if (n != null && n.owner != null) n.owner.lab$nativeFocused(); }
        @Override public boolean shouldReturn(UITextField tf) {
            INode n = ref.get();
            if (n != null && n.owner instanceof android.widget.TextView) ((android.widget.TextView) n.owner).lab$editorAction();
            tf.resignFirstResponder(); return true;
        }
    }
    /** ScrollView / HorizontalScrollView: UIKit scrolling, position reported back to the Android view */
    static final class Scroll extends UIScrollView {
        private final java.lang.ref.WeakReference<INode> ref; boolean userScrolling;   // weak, as for Paint
        INode n() { INode x = ref.get(); return x != null ? x : dead(); }
        Scroll(final INode n) {
            super(new CGRect(0, 0, 1, 1)); ref = new java.lang.ref.WeakReference<INode>(n);
            // the runtime mirrors right-to-left screens itself; left to UIKit, a Hebrew or Arabic phone also moved the
            // scroll bar, to just off the screen's left edge (Fossify Notes, Read Me in Hebrew, iOS 27), so it never showed
            setSemanticContentAttribute(org.robovm.apple.uikit.UISemanticContentAttribute.ForceLeftToRight);
            setDelegate(new ScrollWatch(n));
        }
        @Override public boolean touchesShouldCancelInContentView(UIView v) { return true; }
    }
}
