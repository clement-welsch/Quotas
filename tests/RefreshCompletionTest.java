package fr.widget.quotas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class RefreshCompletionTest {
    public static void main(String[] args) {
        RefreshCompletion completions = new RefreshCompletion();
        Fixture fixture = new Fixture();
        Runnable render = fixture::render;
        completions.subscribe(render);
        completions.subscribe(render);

        fixture.start();
        fixture.finishFailed();
        completions.publish();
        fixture.start();
        fixture.finishFailed();
        if (!"refreshing".equals(fixture.display.get(fixture.display.size() - 1))) {
            throw new AssertionError("Fixture must reproduce the missing second failed preference callback");
        }
        completions.publish();
        assertStates(fixture.display, "refreshing", "failed", "failed", "refreshing", "failed");

        completions.unsubscribe(render);
        completions.publish();
        assertStates(fixture.display, "refreshing", "failed", "failed", "refreshing", "failed");
        System.out.println("Refresh completion tests passed");
    }

    private static void assertStates(List<String> actual, String... expected) {
        if (!actual.equals(Arrays.asList(expected))) throw new AssertionError("Got " + actual);
    }

    private static final class Fixture {
        final List<String> display = new ArrayList<>();
        boolean refreshing;
        boolean failed;

        void start() {
            refreshing = true;
            // Last-attempt timestamp changes and notifies the old UI path.
            render();
        }

        void finishFailed() {
            refreshing = false;
            // Like SharedPreferences, persisting an equal result emits no change callback.
            if (!failed) {
                failed = true;
                render();
            }
        }

        void render() {
            display.add(refreshing ? "refreshing" : failed ? "failed" : "ready");
        }
    }
}
