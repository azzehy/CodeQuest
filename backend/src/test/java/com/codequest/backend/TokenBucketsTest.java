package com.codequest.backend;

import java.time.Duration;

import com.codequest.backend.web.TokenBuckets;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenBucketsTest {

	private static final Duration MINUTE = Duration.ofMinutes(1);

	@Test
	void allowsABurstUpToCapacityThenRejects() {
		MutableClock clock = new MutableClock();
		TokenBuckets buckets = new TokenBuckets(clock);
		for (int i = 0; i < 3; i++) {
			assertThat(buckets.tryAcquire("k", 3, MINUTE).allowed()).isTrue();
		}
		TokenBuckets.Decision rejected = buckets.tryAcquire("k", 3, MINUTE);
		assertThat(rejected.allowed()).isFalse();
		assertThat(rejected.retryAfterSeconds()).isBetween(1L, 20L);
	}

	@Test
	void refillsEvenlyOverTheWindow() {
		MutableClock clock = new MutableClock();
		TokenBuckets buckets = new TokenBuckets(clock);
		for (int i = 0; i < 3; i++) {
			buckets.tryAcquire("k", 3, MINUTE);
		}
		clock.advance(Duration.ofSeconds(10)); // 3 per minute = one token per 20 s
		assertThat(buckets.tryAcquire("k", 3, MINUTE).allowed()).isFalse();
		clock.advance(Duration.ofSeconds(10));
		assertThat(buckets.tryAcquire("k", 3, MINUTE).allowed()).isTrue();
		assertThat(buckets.tryAcquire("k", 3, MINUTE).allowed()).isFalse();
	}

	@Test
	void neverRefillsPastCapacity() {
		MutableClock clock = new MutableClock();
		TokenBuckets buckets = new TokenBuckets(clock);
		buckets.tryAcquire("k", 2, MINUTE);
		clock.advance(Duration.ofHours(5));
		assertThat(buckets.tryAcquire("k", 2, MINUTE).allowed()).isTrue();
		assertThat(buckets.tryAcquire("k", 2, MINUTE).allowed()).isTrue();
		assertThat(buckets.tryAcquire("k", 2, MINUTE).allowed()).isFalse();
	}

	@Test
	void keysAreIndependent() {
		TokenBuckets buckets = new TokenBuckets(new MutableClock());
		assertThat(buckets.tryAcquire("a", 1, MINUTE).allowed()).isTrue();
		assertThat(buckets.tryAcquire("a", 1, MINUTE).allowed()).isFalse();
		assertThat(buckets.tryAcquire("b", 1, MINUTE).allowed()).isTrue();
	}

	@Test
	void idleBucketsAreForgottenOnceTheMapGrowsLarge() {
		MutableClock clock = new MutableClock();
		TokenBuckets buckets = new TokenBuckets(clock);
		for (int i = 0; i < 10_050; i++) {
			buckets.tryAcquire("k" + i, 5, MINUTE);
		}
		clock.advance(Duration.ofMinutes(2));
		buckets.tryAcquire("fresh", 5, MINUTE);
		assertThat(buckets.size()).isLessThan(100);
	}
}
