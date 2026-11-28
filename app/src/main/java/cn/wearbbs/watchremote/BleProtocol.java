package cn.wearbbs.watchremote;

import java.util.UUID;

/**
 * 手表 <-> 手机 BLE 协议常量�? * 手表�?GATT Client（中心），手机是 GATT Server（外设）�? * 两端必须使用完全相同�?UUID�? */
public final class BleProtocol {
    private BleProtocol() {}

    // 自定�?128 �?Service UUID（手表按它过滤扫描，不会误连别的蓝牙设备�?    public static final UUID SERVICE_UUID =
            UUID.fromString("b7a1f000-9e2c-4c8b-8a1e-6f2d3c4b5a60");

    // 手表 -> 手机：写指令（Write�?    public static final UUID CHAR_CMD_UUID =
            UUID.fromString("b7a1f000-9e2c-4c8b-8a1e-6f2d3c4b5a61");

    // 手机 -> 手表：状态回传（Notify�?    public static final UUID CHAR_STATUS_UUID =
            UUID.fromString("b7a1f000-9e2c-4c8b-8a1e-6f2d3c4b5a62");

    // 指令字（UTF-8 字符串，手表写这段文本，手机据此执行�?    public static final String CMD_NEXT       = "NEXT";
    public static final String CMD_PREV       = "PREV";
    public static final String CMD_PLAYPAUSE  = "PLAYPAUSE";
    public static final String CMD_PLAY       = "PLAY";
    public static final String CMD_PAUSE      = "PAUSE";
    public static final String CMD_LIKE       = "LIKE";     // 收藏当前歌曲
    public static final String CMD_UNLIKE     = "UNLIKE";   // 取消收藏
    public static final String CMD_STATUS     = "STATUS";   // 请求当前播放状�?
    // 手机回的 CC2540 兼容广播名（便于手表识别，也用于调试�?    public static final String DEVICE_NAME = "NeteaseRemotePhone";
}
