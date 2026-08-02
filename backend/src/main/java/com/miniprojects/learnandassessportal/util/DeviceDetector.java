package com.miniprojects.learnandassessportal.util;

/**
 * Minimal User-Agent based device detection used to gate the proctored Assessment
 * UI to desktop devices only. Mobile/tablet clients are blocked because the secure
 * exam (fullscreen + webcam + screen share) is not reliably supported there.
 */
public final class DeviceDetector {

    private DeviceDetector() {
    }

    private static final String[] MOBILE_TABLET_MARKERS = {
            "Android", "iPhone", "iPad", "iPod", "Mobile", "BlackBerry", "IEMobile",
            "Opera Mini", "Mobile Safari", "Windows Phone", "Tablet", "Kindle",
            "Silk", "PlayBook", "Nexus", "Galaxy"
    };

    private static final String[] DESKTOP_OS = {
            "Windows", "Mac OS X", "Macintosh", "X11", "Linux", "CrOS", "Ubuntu",
            "Fedora", "Debian"
    };

    /**
     * @return {@code true} if the User-Agent looks like a desktop/laptop device and is
     *         not primarily a touch-centric mobile/tablet client.
     */
    public static boolean isDesktop(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            // Non-browser API clients (e.g. the AI engine or scripting) are allowed; the
            // hard block is intentionally front-end + authenticated browser flows only.
            return true;
        }
        String ua = userAgent.toLowerCase();
        for (String marker : MOBILE_TABLET_MARKERS) {
            if (ua.contains(marker.toLowerCase())) {
                return false;
            }
        }
        for (String os : DESKTOP_OS) {
            if (ua.contains(os.toLowerCase())) {
                return true;
            }
        }
        // Unknown OS but no mobile markers: assume desktop.
        return true;
    }
}