package android.bluetooth;

/** Classic Bluetooth listening: none on iPhone (BluetoothAdapter.listenUsingRfcommWithServiceRecord throws). */
public final class BluetoothServerSocket implements java.io.Closeable {
    private BluetoothServerSocket() {}
    public BluetoothSocket accept() throws java.io.IOException { throw new java.io.IOException("Classic Bluetooth isn't available on iPhone"); }
    public BluetoothSocket accept(int timeout) throws java.io.IOException { return accept(); }
    public void close() {}
}
