package cn.wearbbs.watchremote;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 手表端遥控器（BLE 版）：通过蓝牙 BLE 连接手机端 App，
 * 实现对手机上网易云的 切歌 / 暂停 / 收藏。
 *
 * 继承原生 android.app.Activity（不依赖 AppCompat 主题），兼容手表 ROM。
 */
public class MainActivity extends Activity implements BleClient.Listener {
    private static final int REQ_PERM = 200;

    private BleClient ble;
    private TextView nowPlaying;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView sc = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(16, 16, 16, 16);
        sc.addView(root);

        nowPlaying = new TextView(this);
        nowPlaying.setTextSize(13);
        nowPlaying.setText("未连接手机\n点下面按钮连接");
        root.addView(nowPlaying);

        status = new TextView(this);
        status.setTextSize(11);
        status.setText("");
        root.addView(status);

        root.addView(button("连接手机 (蓝牙)", this::connectBle));
        root.addView(button("上一首", () -> send(BleProtocol.CMD_PREV)));
        root.addView(button("播放 / 暂停", () -> send(BleProtocol.CMD_PLAYPAUSE)));
        root.addView(button("下一首", () -> send(BleProtocol.CMD_NEXT)));
        root.addView(button("♥ 收藏当前", () -> send(BleProtocol.CMD_LIKE)));
        root.addView(button("刷新状态", () -> send(BleProtocol.CMD_STATUS)));

        setContentView(sc);

        ble = new BleClient(this, this);
        requestRuntimePerms();
    }

    private Button button(String text, Runnable onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 110);
        p.setMargins(0, 6, 0, 6);
        b.setLayoutParams(p);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private void requestRuntimePerms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                    || checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_SCAN
                }, REQ_PERM);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM) {
            boolean ok = true;
            for (int r : grantResults) if (r != PackageManager.PERMISSION_GRANTED) ok = false;
            if (!ok) Toast.makeText(this, "需要蓝牙权限才能连接手机", Toast.LENGTH_LONG).show();
        }
    }

    private void connectBle() {
        if (!ble.isBleSupported()) {
            Toast.makeText(this, "此手表不支持 BLE", Toast.LENGTH_LONG).show();
            return;
        }
        status.setText("扫描中…");
        nowPlaying.setText("正在寻找手机…\n（手机端服务需已启动）");
        ble.start();
    }

    private void send(String cmd) {
        if (!ble.isConnected()) {
            Toast.makeText(this, "还没连上手机，先点“连接手机”", Toast.LENGTH_SHORT).show();
            return;
        }
        ble.send(cmd);
    }

    // ===== BleClient.Listener =====
    @Override
    public void onState(String state) {
        status.setText("状态: " + state);
        if ("CONNECTED".equals(state) || "READY".equals(state)) {
            nowPlaying.setText("已连接手机 ✓");
            // 连上后请求一次状态
            ble.send(BleProtocol.CMD_STATUS);
        } else if ("DISCONNECTED".equals(state)) {
            nowPlaying.setText("连接已断开\n正在重连…");
        } else if ("SCANNING".equals(state)) {
            nowPlaying.setText("正在寻找手机…");
        }
    }

    @Override
    public void onStatus(String payload) {
        // 手机回传格式：STATE|title|artist 或 "OK .../ERR ..."
        if (payload == null) return;
        String[] parts = payload.split("\\|", -1);
        if (parts.length >= 3) {
            String st = parts[0];
            String title = parts[1].isEmpty() ? "(未知歌曲)" : parts[1];
            String artist = parts[2];
            String icon = "PLAYING".equals(st) ? "▶ " : ("PAUSED".equals(st) ? "⏸ " : "");
            nowPlaying.setText(icon + title + (artist.isEmpty() ? "" : "\n" + artist));
            status.setText("已连接手机 ✓");
        } else {
            status.setText(payload);
        }
    }

    @Override
    public void onLog(String msg) {
        // 调试日志放小字状态行，避免刷屏
        // status.setText(msg);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (ble != null) ble.close();
    }
}
