package com.miniprojects.learnandassessportal.util;

/**
 * Lightweight User-Agent parser that extracts OS, browser and device family
 * from a raw user agent string. No external dependency — good enough for the
 * result screen's "device details" panel.
 */
public final class UserAgentParser {

    private UserAgentParser() {}

    public static String parseOs(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) return "Unknown";
        String ua = userAgent;
        String platform = "";
        int idx = ua.indexOf("(");
        if (idx >= 0) {
            int end = ua.indexOf(")", idx);
            if (end > idx) platform = ua.substring(idx + 1, end);
        }
        String p = platform.toLowerCase();
        if (p.contains("windows")) return "Windows";
        if (p.contains("mac os") || p.contains("macintosh")) return "macOS";
        if (p.contains("android")) return "Android";
        if (p.contains("iphone") || p.contains("ipad") || p.contains("ios")) return "iOS";
        if (p.contains("linux")) return "Linux";
        if (p.contains("ubuntu")) return "Ubuntu";
        if (p.contains("chrome os")) return "Chrome OS";
        return "Unknown";
    }

    public static String parseBrowser(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) return "Unknown";
        String ua = userAgent.toLowerCase();
        if (ua.contains("edg/")) return "Edge";
        if (ua.contains("opr/")) return "Opera";
        if (ua.contains("samsungbrowser")) return "Samsung Internet";
        if (ua.contains("chrome/")) return "Chrome";
        if (ua.contains("firefox/")) return "Firefox";
        if (ua.contains("safari/")) return "Safari";
        return "Unknown";
    }

    public static String parseDevice(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) return "Unknown";
        String ua = userAgent.toLowerCase();
        if (ua.contains("iphone")) return "iPhone";
        if (ua.contains("ipad")) return "iPad";
        if (ua.contains("macintosh")) return "Mac";
        if (ua.contains("android")) {
            if (ua.contains("mobile")) return "Android Phone";
            return "Android Tablet";
        }
        if (ua.contains("windows")) return "Windows PC";
        if (ua.contains("linux")) return "Linux PC";
        return "Computer";
    }
}
