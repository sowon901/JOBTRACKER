package com.jobtracker.dart.dto;

/** OpenDART 고유번호 파일에서 읽은 기업 식별 정보를 나타낸다. */
public record DartCorpCode(String corpCode, String corpName, String stockCode) {
}
