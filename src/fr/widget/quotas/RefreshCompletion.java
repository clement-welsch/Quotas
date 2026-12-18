package fr.widget.quotas;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** In-process UI signal; subscribers and publication are confined to the Android main thread. */
final class RefreshCompletion {
    private final Set<Runnable> listeners = new LinkedHashSet<>();

    void subscribe(Runnable listener) {
        listeners.add(listener);
    }

    void unsubscribe(Runnable listener) {
        listeners.remove(listener);
    }

    void publish() {
        for (Runnable listener : new ArrayList<>(listeners)) {
            if (listeners.contains(listener)) listener.run();
        }
    }
}
