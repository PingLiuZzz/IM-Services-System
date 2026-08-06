package com.im.service.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 设备信息工具类 — 从 HTTP 请求中提取客户端 IP 和解析 User-Agent 生成友好设备描述。
 */
public final class DeviceUtil {

    private DeviceUtil() {}

    /** 从请求中提取客户端真实 IP */
    public static String extractIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (isEmpty(ip)) ip = request.getHeader("X-Real-IP");
        if (isEmpty(ip)) ip = request.getHeader("Proxy-Client-IP");
        if (isEmpty(ip)) ip = request.getHeader("WL-Proxy-Client-IP");
        if (isEmpty(ip)) ip = request.getRemoteAddr();
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip != null ? ip : "未知";
    }

    /** 解析 User-Agent 生成 Telegram Desktop 风格的设备描述 */
    public static String parseDeviceInfo(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        if (isEmpty(ua)) return "未知设备";

        String uaLower = ua.toLowerCase();
        String os;
        if (uaLower.contains("windows nt 10")) os = "Windows 10";
        else if (uaLower.contains("windows nt 6.3")) os = "Windows 8.1";
        else if (uaLower.contains("windows nt 6.2")) os = "Windows 8";
        else if (uaLower.contains("windows nt 6.1")) os = "Windows 7";
        else if (uaLower.contains("windows")) os = "Windows";
        else if (uaLower.contains("mac os x") || uaLower.contains("macintosh")) os = "macOS";
        else if (uaLower.contains("iphone") || uaLower.contains("ipad")) {
            if (uaLower.contains("iphone")) os = "iPhone";
            else os = "iPad";
            String version = extractVersion(uaLower, "os");
            return os + (version != null ? " · iOS " + version : "");
        }
        else if (uaLower.contains("android")) {
            String version = extractVersion(uaLower, "android");
            return "Android" + (version != null ? " " + version : "");
        }
        else if (uaLower.contains("linux")) os = "Linux";
        else os = "未知系统";

        String browser;
        if (uaLower.contains("edg/")) browser = "Edge " + extractVersion(uaLower, "edg/");
        else if (uaLower.contains("chrome/")) browser = "Chrome " + extractVersion(uaLower, "chrome/");
        else if (uaLower.contains("firefox/")) browser = "Firefox " + extractVersion(uaLower, "firefox/");
        else if (uaLower.contains("safari/") && !uaLower.contains("chrome")) browser = "Safari";
        else browser = null;

        if (browser != null) return os + " · " + browser;
        return os;
    }

    /** 从 UA 中提取版本号 */
    private static String extractVersion(String uaLower, String key) {
        int idx = uaLower.indexOf(key);
        if (idx < 0) return null;
        int start = idx + key.length();
        int end = start;
        while (end < uaLower.length()) {
            char c = uaLower.charAt(end);
            if (c == '.' || (c >= '0' && c <= '9')) { end++; continue; }
            break;
        }
        String raw = uaLower.substring(start, end);
        int firstDot = raw.indexOf('.');
        if (firstDot <= 0) return raw;
        int secondDot = raw.indexOf('.', firstDot + 1);
        if (secondDot > 0) raw = raw.substring(0, secondDot);
        return raw;
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isBlank();
    }
}
