package com.goodcontent.underwatercity.planning;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import java.util.function.Function;

/** Short LRU operations only under the monitor; coalesce identical cold region builds. */
final class RegionPlanCache<K, V> {
    private final Map<K, V> ready = new LinkedHashMap<>(8, 0.75f, true);
    private final Map<K, CompletableFuture<V>> inFlight = new HashMap<>();
    private final Semaphore builders;
    private final int limit;

    RegionPlanCache(int limit, int concurrentBuilds) {
        this.limit = limit;
        this.builders = new Semaphore(concurrentBuilds);
    }

    V get(K key, Function<K, V> factory) {
        CompletableFuture<V> future;
        boolean owner;
        synchronized (this) {
            V cached = ready.get(key);
            if (cached != null) return cached;
            future = inFlight.get(key);
            owner = future == null;
            if (owner) {
                future = new CompletableFuture<>();
                inFlight.put(key, future);
            }
        }
        if (!owner) return future.join();
        builders.acquireUninterruptibly();
        try {
            V value = factory.apply(key);
            synchronized (this) {
                ready.put(key, value);
                if (ready.size() > limit) ready.remove(ready.keySet().iterator().next());
                inFlight.remove(key);
                future.complete(value);
            }
            return value;
        } catch (RuntimeException | Error failure) {
            synchronized (this) {
                inFlight.remove(key);
                future.completeExceptionally(failure);
            }
            throw failure;
        } finally {
            builders.release();
        }
    }

    synchronized int size() { return ready.size(); }
}
