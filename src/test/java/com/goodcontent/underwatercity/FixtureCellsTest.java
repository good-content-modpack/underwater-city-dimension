package com.goodcontent.underwatercity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure unit runner: no native registries, levels, or GameTest. */
public final class FixtureCellsTest {
    public static void main(String[] args) {
        obstructionInLastCellDoesNotWriteAndRetryHasFreshSnapshot();
        restoreContinuesPastARefusedCellAndFailsVerification();
        exceptionalFixtureBodyRestoresEveryTouchedCell();
        System.out.println("Fixture cell units: 3 passed");
    }

    private static void obstructionInLastCellDoesNotWriteAndRetryHasFreshSnapshot() {
        var states = new HashMap<>(Map.of(0, "air", 1, "air", 2, "old block"));
        expectFailure(() -> make(states));
        equal(Map.of(0, "air", 1, "air", 2, "old block"), states);
        states.put(2, "air");
        for (int trial = 0; trial < 2; trial++) {
            try (var fixture = make(states)) {
                fixture.set(0, "glass");
                fixture.set(2, "water");
            }
            equal(Map.of(0, "air", 1, "air", 2, "air"), states);
        }
    }

    private static void restoreContinuesPastARefusedCellAndFailsVerification() {
        var states = new HashMap<>(Map.of(0, "air", 1, "air", 2, "air"));
        var fixture = new FixtureCells<>(List.of(0, 1, 2), states::get, (pos, state) -> {
            if (pos != 0 || !state.equals("air")) states.put(pos, state);
        }, "air"::equals);
        fixture.set(0, "glass");
        fixture.set(2, "water");
        expectFailure(fixture::close);
        equal(Map.of(0, "glass", 1, "air", 2, "air"), states);
    }

    private static void exceptionalFixtureBodyRestoresEveryTouchedCell() {
        var states = new HashMap<>(Map.of(0, "air", 1, "air", 2, "air"));
        expectFailure(() -> {
            try (var fixture = make(states)) {
                fixture.set(0, "glass");
                states.put(2, "flowed water");
                throw new IllegalStateException("Injected fixture assertion");
            }
        });
        equal(Map.of(0, "air", 1, "air", 2, "air"), states);
    }

    private static FixtureCells<Integer, String> make(Map<Integer, String> states) {
        return new FixtureCells<>(List.of(0, 1, 2), states::get, states::put, "air"::equals);
    }

    private static void expectFailure(Runnable action) {
        try { action.run(); }
        catch (IllegalStateException expected) { return; }
        throw new AssertionError("Invalid fixture operation did not fail");
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}
