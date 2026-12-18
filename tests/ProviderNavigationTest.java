package fr.widget.quotas;

import java.util.List;

public final class ProviderNavigationTest {
    private enum Fake { CODEX, COPILOT, THIRD }
    private static int cases;
    public static void main(String[] args) {
        List<Fake> single = List.of(Fake.CODEX);
        List<Fake> many = List.of(Fake.CODEX, Fake.COPILOT, Fake.THIRD);
        eq(Fake.CODEX, ProviderNavigation.resolve(single, null, Fake.CODEX));
        eq(Fake.CODEX, ProviderNavigation.resolve(single, "COPILOT", Fake.CODEX));
        eq(false, ProviderNavigation.needsInitialChoice(single, null));
        eq(true, ProviderNavigation.needsInitialChoice(many, null));
        eq(true, ProviderNavigation.needsInitialChoice(many, "CLAUDE"));
        eq(false, ProviderNavigation.needsInitialChoice(many, "COPILOT"));
        eq(Fake.COPILOT, ProviderNavigation.resolve(many, "COPILOT", Fake.CODEX));
        eq(Fake.THIRD, ProviderNavigation.resolve(many, "THIRD", Fake.CODEX));
        eq(Fake.COPILOT, ProviderNavigation.resolve(List.of(Fake.COPILOT), null, Fake.CODEX));
        eq(1, ProviderNavigation.swipeDirection(-90, 8, 64));
        eq(-1, ProviderNavigation.swipeDirection(120, -40, 64));
        eq(0, ProviderNavigation.swipeDirection(-63, 0, 64));
        eq(0, ProviderNavigation.swipeDirection(-90, 75, 64));
        eq(0, ProviderNavigation.swipeDirection(0, -180, 64));
        eq(Fake.COPILOT, ProviderNavigation.neighbor(many, Fake.CODEX, 1));
        eq(Fake.THIRD, ProviderNavigation.neighbor(many, Fake.COPILOT, 1));
        eq(Fake.THIRD, ProviderNavigation.neighbor(many, Fake.THIRD, 1));
        eq(Fake.CODEX, ProviderNavigation.neighbor(many, Fake.CODEX, -1));
        eq(Fake.CODEX, ProviderNavigation.neighbor(many, Fake.COPILOT, -1));
        eq(Fake.CODEX, ProviderNavigation.neighbor(single, Fake.CODEX, 1));
        System.out.println(cases + " provider navigation tests passed");
    }
    private static void eq(Object expected, Object actual) {
        cases++;
        if (!expected.equals(actual)) throw new AssertionError("case " + cases + ": " + actual);
    }
}
