package com.codequest.backend.web;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory token buckets, one per key. A bucket holds up to {@code capacity} tokens and refills evenly over the
 * window, so a client can burst up to the capacity and then settles at capacity-per-window. State is per process:
 * with several backend instances each would enforce its own limit.
 */
public final class TokenBuckets {

	/** Above this many tracked keys, idle buckets are dropped so memory cannot grow without bound. */
	static final int CLEANUP_THRESHOLD = 10_000;

	public record Decision(boolean allowed, long retryAfterSeconds) {
	}

	private static final class Bucket {
		double tokens;
		long lastMillis;
		int capacity;
		long windowMillis;
	}

	private final Clock clock;
	private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

	public TokenBuckets(Clock clock) {
		this.clock = clock;
	}

	public Decision tryAcquire(String key, int capacity, Duration window) {
		if (buckets.size() > CLEANUP_THRESHOLD) {
			evictIdle();
		}
		long now = clock.millis();
		long windowMillis = Math.max(1, window.toMillis());
		Bucket bucket = buckets.computeIfAbsent(key, k -> {
			Bucket b = new Bucket();
			b.tokens = capacity;
			b.lastMillis = now;
			return b;
		});
		synchronized (bucket) {
			bucket.capacity = capacity;
			bucket.windowMillis = windowMillis;
			double refill = (now - bucket.lastMillis) * (capacity / (double) windowMillis);
			bucket.tokens = Math.min(capacity, bucket.tokens + Math.max(0, refill));
			bucket.lastMillis = now;
			if (bucket.tokens >= 1) {
				bucket.tokens -= 1;
				return new Decision(true, 0);
			}
			double missing = 1 - bucket.tokens;
			long waitMillis = (long) Math.ceil(missing * windowMillis / capacity);
			return new Decision(false, Math.max(1, (waitMillis + 999) / 1000));
		}
	}

	public int size() {
		return buckets.size();
	}

	/** A bucket idle for a whole window is full again, so forgetting it changes nothing. */
	private void evictIdle() {
		long now = clock.millis();
		buckets.entrySet().removeIf(e -> {
			Bucket b = e.getValue();
			synchronized (b) {
				return now - b.lastMillis >= b.windowMillis;
			}
		});
	}
}
