package cn.wearbbs.watchremote;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 手表端 BLE GATT Client（中心/发起方）。
 *
 * 流程：
 *  1) scan() 按 Service UUID 过滤扫描手机端广播
 *  2) 扫到 → connectGatt
 *  3) 发现服务 → 找到 CMD(写) 和 STATUS(通知) 特征
 *  4) 订阅 STATUS 通知
 *  5) send(cmd) 往 CMD 写字符串
 *  6) STATUS 变化通过 Listener 回调
 */
public class BleClient {
    private static final String TAG = "BleClient";
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    public interface Listener {
        void onState(String state);          // CONNECTING / CONNECTED / DISCONNECTED / SCANNING
        void onStatus(String payload);        // 手机回传的状态字符串
        void onLog(String msg);
    }

    private final Context ctx;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());

    private BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic cmdChar;
    private BluetoothGattCharacteristic statusChar;

    private boolean scanning = false;

    public BleClient(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
        BluetoothManager bm = (BluetoothManager) this.ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        this.adapter = bm != null ? bm.getAdapter() : null;
    }

    public boolean isBleSupported() {
        return ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE);
    }

    public boolean isConnected() {
        return gatt != null && cmdChar != null;
    }

    /** 开始扫描并自动连接第一个匹配的手机端 */
    public void start() {
        if (adapter == null || !adapter.isEnabled()) {
            log("蓝牙未开启");
            state("BLUETOOTH_OFF");
            return;
        }
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) {
            log("扫描器不可用（可能缺扫描权限）");
            state("NO_SCANNER");
            return;
        }
        ScanFilter filter = new ScanFilter.Builder()
                .setServiceUuid(new ParcelUuid(BleProtocol.SERVICE_UUID))
                .build();
        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();
        try {
            scanner.startScan(Collections.singletonList(filter), settings, scanCallback);
            scanning = true;
            state("SCANNING");
            log("开始扫描手机端…");
        } catch (SecurityException se) {
            log("缺少扫描权限: " + se.getMessage());
            state("NO_PERMISSION");
        }
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            BluetoothDevice device = result.getDevice();
            log("扫到设备: " + device.getAddress() + " rssi=" + result.getRssi());
            stopScan();
            connect(device);
        }

        @Override
        public void onScanFailed(int errorCode) {
            log("扫描失败 error=" + errorCode);
            state("SCAN_FAILED");
        }
    };

    private void stopScan() {
        if (scanning && scanner != null) {
            try { scanner.stopScan(scanCallback); } catch (Exception ignore) {}
            scanning = false;
        }
    }

    private void connect(BluetoothDevice device) {
        state("CONNECTING");
        log("连接中: " + device.getAddress());
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                gatt = device.connectGatt(ctx, false, gattCallback, BluetoothDevice.TRANSPORT_LE);
            } else {
                gatt = device.connectGatt(ctx, false, gattCallback);
            }
        } catch (SecurityException se) {
            log("连接缺权限: " + se.getMessage());
            state("NO_PERMISSION");
        }
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            log("连接状态 newState=" + newState + " status=" + status);
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                state("CONNECTED");
                try { g.discoverServices(); } catch (SecurityException ignore) {}
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                state("DISCONNECTED");
                cmdChar = null;
                statusChar = null;
                // 自动重连
                main.postDelayed(() -> {
                    if (!isConnected()) start();
                }, 2000);
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            BluetoothGattService svc = g.getService(BleProtocol.SERVICE_UUID);
            if (svc == null) {
                log("未找到目标 Service");
                state("NO_SERVICE");
                return;
            }
            cmdChar = svc.getCharacteristic(BleProtocol.CHAR_CMD_UUID);
            statusChar = svc.getCharacteristic(BleProtocol.CHAR_STATUS_UUID);
            if (cmdChar == null) {
                log("未找到 CMD 特征");
                state("NO_CMD_CHAR");
                return;
            }
            log("服务/特征就绪，订阅状态通知");
            enableNotify(g);
            state("READY");
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            String payload = new String(c.getValue(), StandardCharsets.UTF_8);
            main.post(() -> listener.onStatus(payload));
        }

        @Override
        public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            // 可选日志
        }
    };

    private void enableNotify(BluetoothGatt g) {
        if (statusChar == null) return;
        try {
            g.setCharacteristicNotification(statusChar, true);
            BluetoothGattDescriptor d = statusChar.getDescriptor(CCCD);
            if (d != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                } else {
                    d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    g.writeDescriptor(d);
                }
            }
        } catch (SecurityException se) {
            log("订阅通知缺权限: " + se.getMessage());
        }
    }

    /** 发送指令给手机 */
    public boolean send(String cmd) {
        if (gatt == null || cmdChar == null) {
            log("未连接，无法发送: " + cmd);
            return false;
        }
        byte[] data = cmd.getBytes(StandardCharsets.UTF_8);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(cmdChar, data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
            } else {
                cmdChar.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                cmdChar.setValue(data);
                gatt.writeCharacteristic(cmdChar);
            }
            log("已发送: " + cmd);
            return true;
        } catch (SecurityException se) {
            log("发送缺权限: " + se.getMessage());
            return false;
        }
    }

    public void close() {
        stopScan();
        try { if (gatt != null) gatt.close(); } catch (Exception ignore) {}
        gatt = null;
        cmdChar = null;
        statusChar = null;
    }

    private void state(String s) { main.post(() -> listener.onState(s)); }
    private void log(String m) {
        Log.i(TAG, m);
        main.post(() -> listener.onLog(m));
    }
}
