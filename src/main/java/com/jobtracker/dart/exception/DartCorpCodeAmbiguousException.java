package com.jobtracker.dart.exception;

/** 동일한 이름의 기업이 여러 개 검색된 경우를 나타낸다. */
public class DartCorpCodeAmbiguousException extends RuntimeException {

    /** 검색에 사용한 기업명을 포함해 중복 오류를 생성한다.
     * @param companyName 검색한 기업명
     */
    public DartCorpCodeAmbiguousException(String companyName) {
        super("동일한 이름의 기업이 여러 개 검색되었습니다. 종목코드 등 추가 식별 정보가 필요합니다: " + companyName);
    }
}
