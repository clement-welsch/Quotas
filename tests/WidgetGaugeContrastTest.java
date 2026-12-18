package fr.widget.quotas;

public final class WidgetGaugeContrastTest {
    public static void main(String[] args) {
        int tested = 0;
        for (int r = 0; r <= 255; r += 17) {
            for (int g = 0; g <= 255; g += 17) {
                for (int b = 0; b <= 255; b += 17) {
                    int accent = 0xff000000 | r << 16 | g << 8 | b;
                    int fill = WidgetGaugeContrast.fill(accent);
                    int highlight = WidgetGaugeContrast.highlight(accent);
                    if (contrast(fill, WidgetGaugeContrast.EDGE) < 4.5
                            || contrast(highlight, WidgetGaugeContrast.EDGE) < 4.5) {
                        throw new AssertionError("Contrast against the paired outline is too low");
                    }
                    tested++;
                }
            }
        }
        if (WidgetGaugeContrast.fill(0xff0000ff) == WidgetGaugeContrast.fill(0xffff0000)) {
            throw new AssertionError("Wallpaper accents should remain distinct");
        }
        if (contrast(0xffffffff, WidgetGaugeContrast.EDGE) < 4.5) {
            throw new AssertionError("Dark outline must be visible over bright wallpaper");
        }
        System.out.println("LockStar contrast: " + tested + " palette samples passed.");
    }

    private static double contrast(int a, int b) {
        double x = luminance(a);
        double y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luminance(int color) {
        return 0.2126 * linear((color >>> 16) & 255)
                + 0.7152 * linear((color >>> 8) & 255)
                + 0.0722 * linear(color & 255);
    }

    private static double linear(int value) {
        double c = value / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
