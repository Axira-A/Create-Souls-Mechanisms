package com.vitalink.createsoulsmechanisms.client.render;

import java.util.Objects;
import java.util.function.Supplier;

/** Single-slot, render-thread-only cache. A different key or frame recomputes, including misses. */
public final class RenderFrameSelectionCache<K, V> {
    private boolean computed;
    private K key;
    private V value;

    public void beginFrame() {
        computed = false;
        key = null;
        value = null;
    }

    public V get(K requestedKey, Supplier<? extends V> compute) {
        if (computed && Objects.equals(key, requestedKey)) return value;
        // Commit only after success: a failed pick must be retried, never cached as a miss.
        V result = compute.get();
        key = requestedKey;
        value = result;
        computed = true;
        return result;
    }
}
