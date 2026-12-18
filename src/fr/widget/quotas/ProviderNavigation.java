package fr.widget.quotas;

import java.util.List;

final class ProviderNavigation {
    private ProviderNavigation() {}

    static <P extends Enum<P>> P resolve(List<P> providers, String saved, P fallback) {
        P known = lookup(providers, saved);
        if (known != null) return known;
        return providers.contains(fallback) ? fallback : providers.get(0);
    }

    static <P extends Enum<P>> boolean needsInitialChoice(List<P> providers, String saved) {
        return providers.size() > 1 && lookup(providers, saved) == null;
    }

    private static <P extends Enum<P>> P lookup(List<P> providers, String saved) {
        for (P provider : providers) if (provider.name().equals(saved)) return provider;
        return null;
    }

    static int swipeDirection(float dx, float dy, float minDistance) {
        return Math.abs(dx) >= minDistance && Math.abs(dx) > 1.5f * Math.abs(dy) ? (dx < 0 ? 1 : -1) : 0;
    }

    static <P> P neighbor(List<P> providers, P current, int direction) {
        int index = providers.indexOf(current);
        int target = index + Integer.signum(direction);
        return index >= 0 && target >= 0 && target < providers.size() ? providers.get(target) : current;
    }
}
