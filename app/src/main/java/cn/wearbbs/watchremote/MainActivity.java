package cn.wearbbs.watchremote;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 手表端遥控器：通过 HTTP 调 netease-phone-bridge 桥接服务，
 * 实现对手机的 切歌 / 暂停 / 收藏，并显示手机当前播放的歌。
 *
 * 使用前：把 BRIDGE_BASE 改成跑 server.mjs 那台机器的内网地址。
 *
 * 说明：本 Activity 继承原生 android.app.Activity（不依赖 AppCompat 主题），
 * 兼容各种手表 ROM，避免 Theme.AppCompat 启动崩溃。
 */
public class MainActivity extends Activity {

    // ======== 改成你的桥接服务地址 ========
    private static final String BRIDGE_BASE = "http://192.168.1.50:8770";
    private static final String TOKEN = ""; // 桥接开了 TOKEN 就填这里

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView status;
    private TextView nowPlaying;
    private String currentSongId = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView sc = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 20, 20, 20);
        sc.addView(root);

        nowPlaying = new TextView(this);
        nowPlaying.setTextSize(13);
        nowPlaying.setText("正在连接手机...");
        root.addView(nowPlaying);

        status = new TextView(this);
        status.setTextSize(11);
        status.setText("");
        root.addView(status);

        root.addView(button("上一首", () -> cmd("prev")));
        root.addView(button("播放 / 暂停", () -> cmd("playpause")));
        root.addView(button("下一首", () -> cmd("next")));
        root.addView(button("♥ 收藏当前", this::likeCurrent));
        root.addView(button("刷新", this::fetchNowPlaying));

        setContentView(sc);
        fetchNowPlaying();
    }

    private Button button(String text, Runnable onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 120);
        p.setMargins(0, 8, 0, 8);
        b.setLayoutParams(p);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private void cmd(String action) {
        status.setText("→ " + action);
        pool.execute(() -> {
            String r = httpGet("/cmd?action=" + action + tokenParam());
            ui.post(() -> status.setText(r));
        });
    }

    private void likeCurrent() {
        if (currentSongId.isEmpty()) {
            Toast.makeText(this, "还没拿到当前歌曲", Toast.LENGTH_SHORT).show();
            fetchNowPlaying();
            return;
        }
        status.setText("收藏中...");
        final String id = currentSongId;
        pool.execute(() -> {
            String r = httpGet("/cmd?action=like&like=true&songId=" + id + tokenParam());
            ui.post(() -> status.setText(r));
        });
    }

    private void fetchNowPlaying() {
        pool.execute(() -> {
            String raw = httpGetRaw("/nowplaying" + tokenParam());
            String title = "(未知)", artist = "", id = "";
            try {
                JSONObject o = new JSONObject(raw);
                if (o.has("songId")) id = o.optString("songId", "");
                if (o.has("name")) title = o.optString("name", title);
                if (o.has("artists")) artist = o.optString("artists", "");
                if (o.has("error")) title = "未拿到：" + o.optString("error");
            } catch (Exception e) {
                title = blank(raw);
            }
            final String ft = title, fa = artist, fid = id;
            ui.post(() -> {
                currentSongId = fid;
                nowPlaying.setText(fa.isEmpty() ? ft : ft + "\n" + fa);
            });
        });
    }

    private String blank(String s) { return s == null || s.trim().isEmpty() ? "(空)" : s.trim(); }

    private String tokenParam() {
        return (TOKEN == null || TOKEN.isEmpty()) ? "" : "&token=" + TOKEN;
    }

    private String httpGet(String path) {
        String r = httpGetRaw(path);
        return r.length() > 300 ? r.substring(0, 300) + "..." : r;
    }

    private String httpGetRaw(String path) {
        HttpURLConnection c = null;
        try {
            URL url = new URL(BRIDGE_BASE + path);
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(6000);
            c.setRequestMethod("GET");
            int code = c.getResponseCode();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(
                    code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream()))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } catch (Exception e) {
            return "{\"error\":\"" + e.getMessage() + "\"}";
        } finally {
            if (c != null) c.disconnect();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
    }
}
