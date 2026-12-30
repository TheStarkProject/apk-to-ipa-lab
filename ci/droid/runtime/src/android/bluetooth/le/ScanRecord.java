package android.bluetooth.le;

import android.os.ParcelUuid;
import android.util.SparseArray;
import java.util.*;

/** An advertisement, read from its AD structures (flags, names, service UUIDs and data, manufacturer data, power). */
public final class ScanRecord {
    private final byte[] mBytes; private final List<ParcelUuid> mUuids = new ArrayList<ParcelUuid>(); private final Map<ParcelUuid, byte[]> mServiceData = new HashMap<ParcelUuid, byte[]>();
    private final SparseArray<byte[]> mMaker = new SparseArray<byte[]>(); private String mName; private int mFlags = -1, mTx = Integer.MIN_VALUE;
    private ScanRecord(byte[] b) { mBytes = b; }
    public static ScanRecord parseFromBytes(byte[] b) {
        ScanRecord r = new ScanRecord(b == null ? new byte[0] : b);
        int i = 0;
        while (b != null && i < b.length) {
            int len = b[i] & 0xFF; if (len == 0 || i + 1 + len > b.length) break;
            int type = b[i + 1] & 0xFF; byte[] d = Arrays.copyOfRange(b, i + 2, i + 1 + len);
            switch (type) {
                case 0x01: if (d.length > 0) r.mFlags = d[0] & 0xFF; break;
                case 0x02: case 0x03: for (int k = 0; k + 1 < d.length; k += 2) r.mUuids.add(u16((d[k] & 0xFF) | (d[k + 1] & 0xFF) << 8)); break;
                case 0x06: case 0x07: for (int k = 0; k + 15 < d.length; k += 16) r.mUuids.add(u128(d, k)); break;
                case 0x08: case 0x09: r.mName = new String(d, java.nio.charset.StandardCharsets.UTF_8); break;
                case 0x0A: if (d.length > 0) r.mTx = d[0]; break;
                case 0x16: if (d.length >= 2) r.mServiceData.put(u16((d[0] & 0xFF) | (d[1] & 0xFF) << 8), Arrays.copyOfRange(d, 2, d.length)); break;
                case 0x21: if (d.length >= 16) r.mServiceData.put(u128(d, 0), Arrays.copyOfRange(d, 16, d.length)); break;
                case 0xFF: if (d.length >= 2) r.mMaker.put((d[0] & 0xFF) | (d[1] & 0xFF) << 8, Arrays.copyOfRange(d, 2, d.length)); break;
            }
            i += 1 + len;
        }
        return r;
    }
    private static ParcelUuid u16(int v) { return ParcelUuid.fromString(String.format("0000%04x-0000-1000-8000-00805f9b34fb", v)); }
    private static ParcelUuid u128(byte[] d, int o) { long lo = 0, hi = 0; for (int k = 7; k >= 0; k--) lo = lo << 8 | (d[o + k] & 0xFF); for (int k = 15; k >= 8; k--) hi = hi << 8 | (d[o + k] & 0xFF); return new ParcelUuid(new UUID(hi, lo)); }
    public int getAdvertiseFlags() { return mFlags; }
    public List<ParcelUuid> getServiceUuids() { return mUuids.isEmpty() ? null : mUuids; }
    public List<ParcelUuid> getServiceSolicitationUuids() { return new ArrayList<ParcelUuid>(); }
    public SparseArray<byte[]> getManufacturerSpecificData() { return mMaker; }
    public byte[] getManufacturerSpecificData(int id) { return mMaker.get(id); }
    public Map<ParcelUuid, byte[]> getServiceData() { return mServiceData; }
    public byte[] getServiceData(ParcelUuid u) { return mServiceData.get(u); }
    public int getTxPowerLevel() { return mTx; }
    public String getDeviceName() { return mName; }
    public byte[] getBytes() { return mBytes; }
    @Override public String toString() { return "ScanRecord [mDeviceName=" + mName + ", mServiceUuids=" + mUuids + "]"; }
}
