package android.bluetooth;

public abstract class BluetoothGattCallback {
    public void onPhyUpdate(BluetoothGatt g, int txPhy, int rxPhy, int status) {}
    public void onPhyRead(BluetoothGatt g, int txPhy, int rxPhy, int status) {}
    public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {}
    public void onServicesDiscovered(BluetoothGatt g, int status) {}
    @Deprecated public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {}
    public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value, int status) { onCharacteristicRead(g, c, status); }
    public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {}
    @Deprecated public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {}
    public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) { onCharacteristicChanged(g, c); }
    @Deprecated public void onDescriptorRead(BluetoothGatt g, BluetoothGattDescriptor d, int status) {}
    public void onDescriptorRead(BluetoothGatt g, BluetoothGattDescriptor d, int status, byte[] value) { onDescriptorRead(g, d, status); }
    public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {}
    public void onReliableWriteCompleted(BluetoothGatt g, int status) {}
    public void onReadRemoteRssi(BluetoothGatt g, int rssi, int status) {}
    public void onMtuChanged(BluetoothGatt g, int mtu, int status) {}
    public void onServiceChanged(BluetoothGatt g) {}
}
