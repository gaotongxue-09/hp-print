package com.hp.ipp;

import android.net.Uri;
import android.text.TextUtils;

/**
 * 打印机连接描述符 —— 对应 HP 内部的 {@code mm.i} 结构。
 *
 * <p>protocol 取值与原版一致：
 * {@link #PROTOCOL_FILE}=0、{@link #PROTOCOL_IPP}=1、{@link #PROTOCOL_IPPS}=2、
 * {@link #PROTOCOL_LEGACY}=3（9100 原始数据口）。
 */
public final class PrinterAddress {

    public static final int PROTOCOL_FILE = 0;
    public static final int PROTOCOL_IPP = 1;
    public static final int PROTOCOL_IPPS = 2;
    public static final int PROTOCOL_LEGACY = 3;

    public static final int PORT_IPP = 631;
    public static final int PORT_IPPS = 443;
    public static final int PORT_LEGACY = 9100;

    public static final String DEFAULT_IPP_RESOURCE = "/ipp/print";
    /** 部分老机型自报的 IPP 资源路径。 */
    public static final String ALT_IPP_RESOURCE = "/ipp/printer";

    public final int protocol;
    public final String host;
    public final int port;
    public final String resourcePath;
    /** 云打印设备 ID，局域网打印为 null。 */
    public final String deviceId;
    /**
     * 保留字段（对应 mm.i.f65702f 之外的占位）。真正的 IPP requesting-user-name
     * 走 {@code wPrintJobParams.userName}，这里通常为 null。
     */
    public final String user;
    /** HP 云 (WPP/HPC) token，局域网打印为 null。 */
    public final String token;
    /** 安全打印授权 token，可为 null。 */
    public final String authzToken;

    private PrinterAddress(int protocol, String host, int port, String resourcePath,
                           String deviceId, String user, String token, String authzToken) {
        this.protocol = protocol;
        this.host = host;
        this.port = port <= 0 ? defaultPort(protocol) : port;
        this.resourcePath = resourcePath;
        this.deviceId = deviceId;
        this.user = user;
        this.token = token;
        this.authzToken = authzToken;
    }

    private static int defaultPort(int protocol) {
        switch (protocol) {
            case PROTOCOL_IPPS:
                return PORT_IPPS;
            case PROTOCOL_LEGACY:
                return PORT_LEGACY;
            case PROTOCOL_IPP:
            default:
                return PORT_IPP;
        }
    }

    /** 局域网 IPP：ipp://host:631/ipp/print */
    public static PrinterAddress ipp(String host) {
        return new PrinterAddress(PROTOCOL_IPP, host, PORT_IPP, DEFAULT_IPP_RESOURCE, null, null, null, null);
    }

    /** 局域网 IPPS：ipps://host:443/ipp/print */
    public static PrinterAddress ipps(String host) {
        return new PrinterAddress(PROTOCOL_IPPS, host, PORT_IPPS, DEFAULT_IPP_RESOURCE, null, null, null, null);
    }

    /** 老式 9100 端口（PCL/PCLm 原始流）。 */
    public static PrinterAddress legacy(String host) {
        return new PrinterAddress(PROTOCOL_LEGACY, host, PORT_LEGACY, null, null, null, null, null);
    }

    public static PrinterAddress of(int protocol, String host, int port, String resourcePath) {
        return new PrinterAddress(protocol, host, port, resourcePath, null, null, null, null);
    }

    /**
     * 解析形如 {@code ipp://192.168.1.20:631/ipp/print}、{@code ipps://host/ipp/print}、
     * {@code socket://host:9100} 或裸 {@code host} 的地址字符串。
     * 逻辑对齐 HP 的 om.b.O()：带 scheme 时按 scheme 决定协议，端口缺省分别落 443/631/9100。
     */
    public static PrinterAddress parse(String address) {
        if (TextUtils.isEmpty(address)) {
            throw new IllegalArgumentException("address is empty");
        }
        String a = address.trim();
        if (!a.contains("://")) {
            return ipp(a);
        }
        Uri uri = Uri.parse(a);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.US);
        String host = uri.getHost();
        if (TextUtils.isEmpty(host)) {
            throw new IllegalArgumentException("no host in " + address);
        }
        String path = uri.getPath();
        int port = uri.getPort();
        switch (scheme) {
            case "ipps":
                return new PrinterAddress(PROTOCOL_IPPS, host, port > 0 ? port : PORT_IPPS,
                        TextUtils.isEmpty(path) ? DEFAULT_IPP_RESOURCE : path, null, null, null, null);
            case "socket":
            case "legacy":
                return new PrinterAddress(PROTOCOL_LEGACY, host, port > 0 ? port : PORT_LEGACY,
                        null, null, null, null, null);
            case "ipp":
            default:
                return new PrinterAddress(PROTOCOL_IPP, host, port > 0 ? port : PORT_IPP,
                        TextUtils.isEmpty(path) ? DEFAULT_IPP_RESOURCE : path, null, null, null, null);
        }
    }

    public PrinterAddress withProtocol(int newProtocol) {
        return new PrinterAddress(newProtocol, host, defaultPort(newProtocol), resourcePath,
                deviceId, user, token, authzToken);
    }

    public PrinterAddress withPort(int newPort) {
        return new PrinterAddress(protocol, host, newPort, resourcePath, deviceId, user, token, authzToken);
    }

    public PrinterAddress withResourcePath(String newPath) {
        return new PrinterAddress(protocol, host, port, newPath, deviceId, user, token, authzToken);
    }

    public PrinterAddress withUser(String newUser) {
        return new PrinterAddress(protocol, host, port, resourcePath, deviceId, newUser, token, authzToken);
    }

    /** 云端（WPP/HPC）：ipps://host/avatar/v1/{deviceId}/ipp/print */
    public static PrinterAddress cloud(String host, String deviceId, String token) {
        return new PrinterAddress(PROTOCOL_IPPS, host, PORT_IPPS,
                "/avatar/v1/" + deviceId + "/ipp/print", deviceId, null, token, null);
    }

    public String protocolName() {
        switch (protocol) {
            case PROTOCOL_FILE:
                return "file";
            case PROTOCOL_IPP:
                return "ipp";
            case PROTOCOL_IPPS:
                return "ipps";
            case PROTOCOL_LEGACY:
                return "legacy";
            default:
                return "unknown";
        }
    }

    public String toUri() {
        if (protocol == PROTOCOL_LEGACY) {
            return "socket://" + host + ":" + port;
        }
        return (protocol == PROTOCOL_IPPS ? "ipps" : "ipp") + "://" + host + ":" + port
                + (resourcePath == null ? "" : resourcePath);
    }

    @Override
    public String toString() {
        return "PrinterAddress[" + protocolName() + " " + host + ":" + port
                + (resourcePath == null ? "" : resourcePath) + "]";
    }
}
