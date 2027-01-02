package in.rahulojha.urlshortner.service;

import java.util.Locale;

/** Best-effort classification. Only this category travels with the click. */
public enum DeviceType {
    MOBILE, DESKTOP, TABLET, UNKNOWN;

    public static DeviceType parse(String userAgent) {
        if (userAgent == null) return UNKNOWN;
        String ua = userAgent.toLowerCase(Locale.ROOT);
        if (ua.contains("bot") || ua.contains("crawler") || ua.contains("spider")) return UNKNOWN;
        if (ua.contains("ipad") || ua.contains("tablet") || ua.contains("kindle")
                || ua.contains("silk/") || (ua.contains("macintosh") && ua.contains("mobile"))) return TABLET;
        if (ua.contains("mobile") || ua.contains("iphone") || ua.contains("ipod")
                || ua.contains("windows phone")) return MOBILE;
        if (ua.contains("android")) return TABLET;
        if (ua.contains("windows nt") || ua.contains("macintosh") || ua.contains("x11")
                || ua.contains("cros ")) return DESKTOP;
        return UNKNOWN;
    }
}
