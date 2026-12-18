package fr.widget.quotas;

public final class SettingsPolicyTest {
    public static void main(String[] args) {
        for (int value : new int[]{0, 15, 30, 60}) check(SettingsPolicy.refreshMinutes(value) == value);
        check(SettingsPolicy.refreshMinutes(-1) == 15);
        check(SettingsPolicy.refreshMinutes(5) == 15);
        check(SettingsPolicy.lockStarTutorial("Samsung", true, true));
        check(!SettingsPolicy.lockStarTutorial("Samsung", false, true));
        check(!SettingsPolicy.lockStarTutorial("Samsung", true, false));
        check(!SettingsPolicy.lockStarTutorial("Google", true, true));
        check(!SettingsPolicy.lockStarTutorial(null, true, true));
        check(SettingsPolicy.quiet(1380, 1320, 420));
        check(SettingsPolicy.quiet(0, 1320, 420));
        check(!SettingsPolicy.quiet(420, 1320, 420));
        check(!SettingsPolicy.quiet(720, 1320, 420));
        check(SettingsPolicy.quiet(480, 480, 600));
        check(!SettingsPolicy.quiet(600, 480, 600));
        check(!SettingsPolicy.quiet(0, 0, 0));
        System.out.println("SettingsPolicyTest passed");
    }
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Settings policy check failed");
    }
}
