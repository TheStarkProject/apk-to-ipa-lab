package android.bluetooth;

public abstract class BluetoothGattServerCallback {
    public void onConnectionStateChange(BluetoothDevice d, int status, int newState) {}
    public void onServiceAdded(int status, BluetoothGattService s) {}
}
