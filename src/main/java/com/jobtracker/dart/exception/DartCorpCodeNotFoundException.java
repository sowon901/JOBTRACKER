package com.jobtracker.dart.exception;

/** 기업명으로 OpenDART 고유번호를 찾지 못한 경우를 나타낸다. */
public class DartCorpCodeNotFoundException extends RuntimeException {

    /** 검색에 사용한 기업명을 포함해 미검색 오류를 생성한다.
     * @param companyName 검색한 기업명
     */
    public DartCorpCodeNotFoundException(String companyName) {
        super("OpenDART 고유번호를 찾을 수 없습니다: " + companyName);
    }
}
