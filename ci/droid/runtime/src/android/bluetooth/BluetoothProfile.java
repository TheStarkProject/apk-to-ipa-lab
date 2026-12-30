package android.bluetooth;

public interface BluetoothProfile {
    int STATE_DISCONNECTED = 0, STATE_CONNECTING = 1, STATE_CONNECTED = 2, STATE_DISCONNECTING = 3;
    int HEADSET = 1, A2DP = 2, HEALTH = 3, HID_DEVICE = 19, GATT = 7, GATT_SERVER = 8, HEARING_AID = 21, LE_AUDIO = 22;
    String EXTRA_STATE = "android.bluetooth.profile.extra.STATE", EXTRA_PREVIOUS_STATE = "android.bluetooth.profile.extra.PREVIOUS_STATE";
    java.util.List<BluetoothDevice> getConnectedDevices();
    java.util.List<BluetoothDevice> getDevicesMatchingConnectionStates(int[] states);
    int getConnectionState(BluetoothDevice device);
    interface ServiceListener { void onServiceConnected(int profile, BluetoothProfile proxy); void onServiceDisconnected(int profile); }
}
