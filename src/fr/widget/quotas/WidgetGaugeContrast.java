package fr.widget.quotas;

/** Transparent LockStar artwork uses a paired keyline and wallpaper-tinted fill. */
final class WidgetGaugeContrast {
    static final int EDGE = 0xff161b26;

    private WidgetGaugeContrast() {}

    static int fill(int accent) {
        return tint(accent, 0.72f);
    }

    static int highlight(int accent) {
        return tint(accent, 0.88f);
    }

    private static int tint(int accent, float white) {
        return 0xff000000
                | tintChannel((accent >>> 16) & 255, white) << 16
                | tintChannel((accent >>> 8) & 255, white) << 8
                | tintChannel(accent & 255, white);
    }

    private static int tintChannel(int value, float white) {
        return Math.round(value * (1f - white) + 255 * white);
    }
}
