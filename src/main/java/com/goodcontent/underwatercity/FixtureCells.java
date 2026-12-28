package com.goodcontent.underwatercity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** Snapshot every disposable cell before the first write; restore and verify even after a refused write. */
final class FixtureCells<P, S> implements AutoCloseable {
    private final Map<P, S> before = new LinkedHashMap<>();
    private final Function<P, S> read;
    private final BiConsumer<P, S> write;
    private boolean dirty, closed;

    FixtureCells(Iterable<P> cells, Function<P, S> read, BiConsumer<P, S> write, Predicate<S> vacant) {
        this.read = read;
        this.write = write;
        for (P cell : cells) {
            S state = read.apply(cell);
            if (!vacant.test(state)) throw new IllegalStateException("Fixture overlaps existing state at " + cell);
            before.put(cell, state);
        }
    }

    void set(P cell, S state) {
        if (closed || !before.containsKey(cell)) throw new IllegalStateException("Unowned fixture cell " + cell);
        dirty = true;
        writeVerified(cell, state);
    }

    private void writeVerified(P cell, S state) {
        if (!Objects.equals(read.apply(cell), state)) write.accept(cell, state);
        if (!Objects.equals(read.apply(cell), state)) throw new IllegalStateException("Fixture write did not take effect at " + cell);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        if (!dirty) return;
        RuntimeException failure = null;
        for (var entry : before.entrySet()) {
            try { writeVerified(entry.getKey(), entry.getValue()); }
            catch (RuntimeException error) { failure = combine(failure, error); }
        }
        for (var entry : before.entrySet()) {
            try {
                if (!Objects.equals(read.apply(entry.getKey()), entry.getValue()))
                    throw new IllegalStateException("Fixture state not restored at " + entry.getKey());
            } catch (RuntimeException error) { failure = combine(failure, error); }
        }
        if (failure != null) throw failure;
    }

    private static RuntimeException combine(RuntimeException prior, RuntimeException next) {
        if (prior == null) return next;
        if (prior != next) prior.addSuppressed(next);
        return prior;
    }
}
