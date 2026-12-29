package android.bluetooth;

/** Classic Bluetooth (RFCOMM serial): iPhone lets apps talk only to Bluetooth Low Energy devices (and to MFi accessories
 *  Apple certified), so connect() fails as it does with no device in range. */
public final class BluetoothSocket implements java.io.Closeable {
    private final BluetoothDevice mDevice;
    BluetoothSocket(BluetoothDevice d) { mDevice = d; }
    public void connect() throws java.io.IOException { throw new java.io.IOException("read failed, socket might closed or timeout: Classic Bluetooth isn't available on iPhone"); }
    public boolean isConnected() { return false; }
    public BluetoothDevice getRemoteDevice() { return mDevice; }
    public java.io.InputStream getInputStream() throws java.io.IOException { throw new java.io.IOException("not connected"); }
    public java.io.OutputStream getOutputStream() throws java.io.IOException { throw new java.io.IOException("not connected"); }
    public int getMaxTransmitPacketSize() { return 0; }
    public int getMaxReceivePacketSize() { return 0; }
    public int getConnectionType() { return 1; }
    public void close() {}
}
