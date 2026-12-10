package com.jobtracker.dart.service;

import com.jobtracker.dart.dto.DartCorpCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

/** OpenDART 기업 고유번호 목록을 메모리에 일정 시간 보관한다. */
final class DartCorpCodeCache {

    private final Supplier<List<DartCorpCode>> loader;
    private final Clock clock;
    private final Duration ttl;
    private volatile CachedCorpCodes cachedCorpCodes;

    /** 캐시 만료 시 목록을 가져올 공급자와 시간 정책을 설정한다.
     * @param loader 기업 고유번호 목록 공급자
     * @param clock 캐시 만료 시각 계산에 사용할 시계
     * @param ttl 목록을 보관할 기간
     */
    DartCorpCodeCache(Supplier<List<DartCorpCode>> loader, Clock clock, Duration ttl) {
        this.loader = loader;
        this.clock = clock;
        this.ttl = ttl;
    }

    /** 유효한 캐시가 없으면 목록을 한 번 불러와 만료 시각까지 보관한다.
     * @return 불변 기업 고유번호 목록
     */
    List<DartCorpCode> get() {
        CachedCorpCodes current = cachedCorpCodes;
        Instant now = clock.instant();
        if (isValid(current, now)) {
            return current.corpCodes();
        }

        synchronized (this) {
            current = cachedCorpCodes;
            now = clock.instant();
            if (isValid(current, now)) {
                return current.corpCodes();
            }

            List<DartCorpCode> corpCodes = List.copyOf(loader.get());
            cachedCorpCodes = new CachedCorpCodes(corpCodes, now.plus(ttl));
            return corpCodes;
        }
    }

    private static boolean isValid(CachedCorpCodes cached, Instant now) {
        return cached != null && now.isBefore(cached.expiresAt());
    }

    private record CachedCorpCodes(List<DartCorpCode> corpCodes, Instant expiresAt) {
    }
}
