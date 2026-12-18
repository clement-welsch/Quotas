package fr.widget.quotas;

final class SettingsPolicy {
    private SettingsPolicy() {}
    static int refreshMinutes(int value) {
        return value == 0 || value == 15 || value == 30 || value == 60 ? value : 15;
    }
    static boolean lockStarTutorial(String manufacturer, boolean verified, boolean enabled) {
        return enabled && verified && "samsung".equalsIgnoreCase(manufacturer);
    }
    static boolean quiet(int minute, int start, int end) {
        if (minute < 0 || minute >= 1440 || start < 0 || start >= 1440
                || end < 0 || end >= 1440 || start == end) return false;
        return start < end ? minute >= start && minute < end : minute >= start || minute < end;
    }
}
