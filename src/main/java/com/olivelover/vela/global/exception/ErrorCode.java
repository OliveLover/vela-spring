package com.olivelover.vela.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // 400
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    OVERPAYMENT(HttpStatus.BAD_REQUEST, "미수금을 초과하는 금액입니다."),
    FILE_TOO_LARGE(HttpStatus.BAD_REQUEST, "파일 용량이 너무 커요. 10MB 이하로 올려주세요."),
    INVALID_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "현재 비밀번호가 올바르지 않습니다."),
    INVALID_VERIFICATION_TOKEN(HttpStatus.BAD_REQUEST, "유효하지 않거나 만료된 인증 링크입니다."),
    INVALID_RESET_TOKEN(HttpStatus.BAD_REQUEST, "유효하지 않거나 만료된 링크입니다. 다시 요청해주세요."),

    // 401
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다."),
    EXPIRED_TOKEN(HttpStatus.UNAUTHORIZED, "만료된 토큰입니다."),
    REFRESH_TOKEN_REUSED(HttpStatus.UNAUTHORIZED, "이미 사용된 토큰입니다. 다시 로그인해주세요."),

    // 403
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "권한이 없습니다."),
    FORBIDDEN_SHOP_ACCESS(HttpStatus.FORBIDDEN, "해당 매장에 접근할 수 없습니다."),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "이메일 인증이 필요합니다. 받은 메일함을 확인해주세요."),
    ACCOUNT_DEACTIVATED(HttpStatus.FORBIDDEN, "비활성화된 계정입니다. 운영팀에 문의해주세요."),
    SHOP_DEACTIVATED(HttpStatus.FORBIDDEN, "비활성화된 매장입니다. 운영팀에 문의해주세요."),

    // 404
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."),
    SHOP_NOT_FOUND(HttpStatus.NOT_FOUND, "매장을 찾을 수 없습니다."),
    STAFF_NOT_FOUND(HttpStatus.NOT_FOUND, "직원을 찾을 수 없습니다."),
    SERVICE_NOT_FOUND(HttpStatus.NOT_FOUND, "시술을 찾을 수 없습니다."),
    CUSTOMER_NOT_FOUND(HttpStatus.NOT_FOUND, "고객을 찾을 수 없습니다."),
    BOOKING_NOT_FOUND(HttpStatus.NOT_FOUND, "예약을 찾을 수 없습니다."),
    CONSULTATION_NOT_FOUND(HttpStatus.NOT_FOUND, "상담을 찾을 수 없습니다."),
    CHANGELOG_ENTRY_NOT_FOUND(HttpStatus.NOT_FOUND, "변경 로그 항목을 찾을 수 없습니다."),
    TUTORIAL_NOT_FOUND(HttpStatus.NOT_FOUND, "튜토리얼을 찾을 수 없습니다."),
    PLAN_NOT_FOUND(HttpStatus.NOT_FOUND, "플랜을 찾을 수 없습니다."),
    SHOP_SUBSCRIPTION_NOT_FOUND(HttpStatus.NOT_FOUND, "구독 정보를 찾을 수 없습니다."),
    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "결제 내역을 찾을 수 없습니다."),
    PHOTO_NOT_FOUND(HttpStatus.NOT_FOUND, "사진을 찾을 수 없습니다."),
    MEMBERSHIP_PLAN_NOT_FOUND(HttpStatus.NOT_FOUND, "회원권 상품을 찾을 수 없습니다."),
    CUSTOMER_MEMBERSHIP_NOT_FOUND(HttpStatus.NOT_FOUND, "회원권을 찾을 수 없습니다."),
    SUBSCRIPTION_PLAN_NOT_FOUND(HttpStatus.NOT_FOUND, "구독 상품을 찾을 수 없습니다."),
    CUSTOMER_SUBSCRIPTION_NOT_FOUND(HttpStatus.NOT_FOUND, "구독을 찾을 수 없습니다."),
    CUSTOMER_SUBSCRIPTION_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "구독 항목을 찾을 수 없습니다."),

    // 409
    PLAN_STAFF_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "플랜 최대 직원 수를 초과했어요."),
    PLAN_PHOTO_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "플랜 최대 업로드 장수를 초과했어요."),
    EMAIL_DUPLICATED(HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다."),
    SLUG_DUPLICATED(HttpStatus.CONFLICT, "이미 사용 중인 주소입니다."),
    CUSTOMER_PHONE_DUPLICATED(HttpStatus.CONFLICT, "이미 등록된 전화번호입니다."),
    BOOKING_TIME_CONFLICT(HttpStatus.CONFLICT, "해당 시간대에 이미 예약이 있습니다."),
    CONSULTATION_TIME_CONFLICT(HttpStatus.CONFLICT, "해당 시간대에 이미 상담이 있습니다."),
    CONSULTATION_HAS_BOOKINGS(HttpStatus.CONFLICT, "이 상담에서 생성된 예약이 있어 삭제할 수 없습니다."),
    BOOKING_PAYMENT_CONFIRMED(HttpStatus.CONFLICT, "결제 확인된 예약은 삭제할 수 없습니다. 수납 정보에서 결제를 먼저 취소해 주세요."),
    BOOKING_CANCEL_REQUIRES_REFUND(HttpStatus.CONFLICT, "결제 확인된 예약은 상태만으로 취소할 수 없습니다. 환불 처리를 먼저 진행해 주세요."),
    PASSWORD_RESET_COOLDOWN(HttpStatus.CONFLICT, "방금 재설정 메일을 보냈어요. 잠시 후 다시 시도해주세요."),
    BOOKING_NOT_REFUNDABLE(HttpStatus.CONFLICT, "환불할 수 있는 결제 내역이 없습니다."),
    BOOKING_ALREADY_REFUNDED(HttpStatus.CONFLICT, "이미 환불된 예약입니다."),
    BOOKING_GROUP_REFUND_NOT_SUPPORTED(HttpStatus.CONFLICT, "그룹 예약은 아직 환불을 지원하지 않습니다."),
    BOOKING_REFUND_EXCEEDS_PAID(HttpStatus.CONFLICT, "환불 금액이 실제로 받은 결제 금액보다 많습니다."),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "변경할 수 없는 상태입니다."),
    SERVICE_STILL_ACTIVE(HttpStatus.CONFLICT, "비활성화된 서비스만 삭제할 수 있습니다."),
    STAFF_STILL_ACTIVE(HttpStatus.CONFLICT, "비활성화된 직원만 삭제할 수 있습니다."),
    MEMBERSHIP_PLAN_STILL_ACTIVE(HttpStatus.CONFLICT, "비활성화된 회원권 상품만 삭제할 수 있습니다."),
    MEMBERSHIP_PLAN_INACTIVE(HttpStatus.CONFLICT, "판매 중단된 회원권 상품입니다."),
    MEMBERSHIP_PLAN_SERVICE_INACTIVE(HttpStatus.CONFLICT, "연결된 서비스가 비활성화되어 있어서 활성화할 수 없습니다. 서비스를 먼저 활성화해주세요."),
    MEMBERSHIP_EXPIRED(HttpStatus.CONFLICT, "만료된 회원권입니다."),
    MEMBERSHIP_NO_REMAINING(HttpStatus.CONFLICT, "남은 금액/횟수가 없는 회원권입니다."),
    MEMBERSHIP_SERVICE_MISMATCH(HttpStatus.CONFLICT, "이 예약의 시술에 쓸 수 없는 회원권입니다."),
    MEMBERSHIP_ALREADY_REFUNDED(HttpStatus.CONFLICT, "이미 환불된 회원권입니다."),
    MEMBERSHIP_NOT_REFUNDABLE(HttpStatus.CONFLICT, "환불할 수 있는 결제 내역이 없습니다."),
    MEMBERSHIP_REFUND_EXCEEDS_PAID(HttpStatus.CONFLICT, "환불 금액이 실제로 받은 결제 금액보다 많습니다."),
    SUBSCRIPTION_PLAN_STILL_ACTIVE(HttpStatus.CONFLICT, "비활성화된 구독 상품만 삭제할 수 있습니다."),
    SUBSCRIPTION_PLAN_INACTIVE(HttpStatus.CONFLICT, "판매 중단된 구독 상품입니다."),
    SUBSCRIPTION_PLAN_SERVICE_INACTIVE(HttpStatus.CONFLICT, "연결된 서비스가 비활성화되어 있어서 활성화할 수 없습니다. 서비스를 먼저 활성화해주세요."),
    SUBSCRIPTION_EXPIRED(HttpStatus.CONFLICT, "만료된 구독입니다."),
    SUBSCRIPTION_NO_REMAINING(HttpStatus.CONFLICT, "남은 금액/횟수가 없는 구독입니다."),
    SUBSCRIPTION_SERVICE_MISMATCH(HttpStatus.CONFLICT, "이 예약의 시술에 쓸 수 없는 구독입니다."),
    SUBSCRIPTION_ALREADY_REFUNDED(HttpStatus.CONFLICT, "이미 환불된 구독입니다."),
    SUBSCRIPTION_NOT_REFUNDABLE(HttpStatus.CONFLICT, "환불할 수 있는 결제 내역이 없습니다."),
    SUBSCRIPTION_REFUND_EXCEEDS_PAID(HttpStatus.CONFLICT, "환불 금액이 실제로 받은 결제 금액보다 많습니다."),

    // 422
    CUSTOMER_BLACKLISTED(HttpStatus.UNPROCESSABLE_CONTENT, "예약할 수 없는 고객입니다."),

    // 500
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;
}
