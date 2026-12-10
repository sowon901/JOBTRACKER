package com.jobtracker.dart.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.jobtracker.dart.dto.DartCorpCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** 기업 고유번호 캐시의 만료와 재조회 동작을 검증한다. */
class DartCorpCodeCacheTest {

    @Test
    void reusesCachedCodesUntilTtlExpires() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-10T00:00:00Z"));
        AtomicInteger loads = new AtomicInteger();
        List<DartCorpCode> codes = List.of(new DartCorpCode("00126380", "삼성전자", "005930"));
        DartCorpCodeCache cache = new DartCorpCodeCache(() -> {
            loads.incrementAndGet();
            return codes;
        }, clock, Duration.ofHours(24));

        assertEquals(codes, cache.get());
        assertEquals(codes, cache.get());
        assertEquals(1, loads.get());

        clock.advance(Duration.ofHours(24));

        assertEquals(codes, cache.get());
        assertEquals(2, loads.get());
    }

    @Test
    void doesNotCacheFailedLoads() {
        AtomicInteger loads = new AtomicInteger();
        List<DartCorpCode> codes = List.of(new DartCorpCode("00126380", "삼성전자", "005930"));
        DartCorpCodeCache cache = new DartCorpCodeCache(() -> {
            if (loads.incrementAndGet() == 1) {
                throw new IllegalStateException("temporary failure");
            }
            return codes;
        }, Clock.systemUTC(), Duration.ofHours(24));

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, cache::get);

        assertEquals(codes, cache.get());
        assertEquals(2, loads.get());
    }

    private static final class MutableClock extends Clock {

        private Instant instant;
        private final ZoneId zone;

        private MutableClock(Instant instant) {
            this(instant, ZoneId.of("UTC"));
        }

        private MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this.zone.equals(zone) ? this : new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }
    }
}
