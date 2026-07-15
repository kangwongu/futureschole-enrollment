package com.study.futureschole.common.exception;

public enum ErrorCode {
    VALIDATION_FAILED,          // 검증 실패
    ENTITY_NOT_FOUND,           // 엔티티 조회 실패
    INVALID_REQUEST_BODY,       // 잘못된 요청
    INVALID_STATE_TRANSITION,
    CAPACITY_EXCEEDED,          // 정원 초과
    DUPLICATE_ENROLLMENT,       // 동일 강의 중복 신청
    ACCESS_DENIED,              // 본인 소유가 아닌 리소스에 대한 접근
    CANCELLATION_PERIOD_EXPIRED, // 취소 가능 기간 초과
    INTERNAL_SERVER_ERROR,      // 예상하지 못한 서버 오류
}
