package com.jobtracker.dart.exception;

/** OpenDART 요청 또는 응답 처리 중 발생한 오류를 나타낸다. */
public class DartApiException extends RuntimeException {

    /** 원인 예외와 함께 OpenDART 연동 오류를 생성한다.
     * @param message 오류 설명
     * @param cause 원인 예외
     */
    public DartApiException(String message, Throwable cause) {
        super(message, cause);
    }

    /** OpenDART 연동 오류를 생성한다.
     * @param message 오류 설명
     */
    public DartApiException(String message) {
        super(message);
    }
}
