package com.google.android.gms.ads.internal;

import android.os.Binder;
import android.os.Parcel;
import android.os.RemoteException;
import lab.droid.gms.AdsEngine;

/**
 * The runtime's copy of Google's ads engine entry point. The app's half of Google's ads kit loads this class by name
 * and, finding no local interface on it, talks to it through numbered binder calls (IClientApi), as it would talk to
 * Play services' own engine. lab.droid.gms.AdsEngine answers them with Google's iPhone ads kit.
 */
public final class ClientApi extends Binder {
    static final String DESCRIPTOR = "com.google.android.gms.ads.internal.client.IClientApi";
    public ClientApi() { super(DESCRIPTOR); }
    @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
        if (code == INTERFACE_TRANSACTION || code == PING_TRANSACTION || code > 0xFFFFFF) return super.onTransact(code, in, out, flags);
        try { in.enforceInterface(DESCRIPTOR); } catch (Throwable t) { /* ours */ }
        return AdsEngine.clientApi(code, in, out);
    }
}
