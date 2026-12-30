package android.bluetooth;

import java.util.ArrayList;
import java.util.List;

/** Android's Bluetooth: Bluetooth Low Energy through iPhone's CoreBluetooth (lab.droid.Ble). */
public final class BluetoothManager {
    public BluetoothAdapter getAdapter() { return BluetoothAdapter.getDefaultAdapter(); }
    public List<BluetoothDevice> getConnectedDevices(int profile) { return profile == BluetoothProfile.GATT ? BluetoothGatt.lab$connected() : new ArrayList<BluetoothDevice>(); }
    public int getConnectionState(BluetoothDevice d, int profile) { return profile == BluetoothProfile.GATT && BluetoothGatt.lab$connected().contains(d) ? BluetoothProfile.STATE_CONNECTED : BluetoothProfile.STATE_DISCONNECTED; }
    public List<BluetoothDevice> getDevicesMatchingConnectionStates(int profile, int[] states) { return getConnectedDevices(profile); }
    public BluetoothGattServer openGattServer(android.content.Context c, BluetoothGattServerCallback cb) { return null; }
}
