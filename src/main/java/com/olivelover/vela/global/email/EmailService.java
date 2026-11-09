package com.olivelover.vela.global.email;

import com.olivelover.vela.global.config.SesProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.ses.SesClient;
import software.amazon.awssdk.services.ses.model.Body;
import software.amazon.awssdk.services.ses.model.Content;
import software.amazon.awssdk.services.ses.model.Destination;
import software.amazon.awssdk.services.ses.model.Message;
import software.amazon.awssdk.services.ses.model.SendEmailRequest;

// 인증/비밀번호 재설정 메일 발송 — 발송 실패(SES 미설정, 샌드박스 상태에서 미인증 수신자 등)가
// 가입/비밀번호 찾기 자체를 막지 않도록 예외를 여기서 삼킴(로그만 남김). 2026-11-09 기준 SES
// 발신 주소가 아직 인증 전이라 당장은 항상 이 경로로 빠질 수 있음 — 운영 전엔 SES 콘솔에서
// fromAddress(또는 도메인)를 인증하고, 샌드박스 상태면 프로덕션 액세스도 신청해야 함
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailService {

    private final SesClient sesClient;
    private final SesProperties sesProperties;

    public void sendVerificationEmail(String to, String verifyUrl) {
        send(to, "[Vela] 이메일 인증을 완료해주세요",
                "Vela 가입을 환영해요!", "아래 버튼을 눌러 이메일을 인증해주세요(24시간 이내 유효).",
                verifyUrl, "이메일 인증하기", "본인이 가입하지 않으셨다면 이 메일을 무시해주세요.");
    }

    public void sendPasswordResetEmail(String to, String resetUrl) {
        send(to, "[Vela] 비밀번호 재설정",
                "비밀번호 재설정을 요청하셨네요.", "아래 버튼을 눌러 새 비밀번호를 설정해주세요(1시간 이내 유효).",
                resetUrl, "비밀번호 재설정하기", "요청하지 않으셨다면 이 메일을 무시해주세요. 비밀번호는 바뀌지 않습니다.");
    }

    // 텍스트만 보내면 메일 클라이언트에 따라 링크가 하이퍼링크로 안 잡혀서 수동으로 복사해야
    // 하는 경우가 있어(2026-11-09 네이버메일에서 확인됨), HTML 본문에 클릭 가능한 버튼을 같이
    // 넣어서 보냄 — SES는 Body에 text/html을 동시에 넣을 수 있고, 클라이언트가 html을 못
    // 읽으면 text로 자동 대체됨
    private void send(String to, String subject, String intro, String desc, String url, String buttonLabel, String footer) {
        String textBody = intro + "\n\n" + desc + "\n\n" + url + "\n\n" + footer;
        String htmlBody = """
                <div style="font-family: -apple-system, sans-serif; max-width: 480px; margin: 0 auto; padding: 24px;">
                  <p style="font-size: 16px; font-weight: 700; color: #111827;">%s</p>
                  <p style="font-size: 14px; color: #374151; line-height: 1.6;">%s</p>
                  <p style="margin: 28px 0;">
                    <a href="%s" style="display: inline-block; padding: 12px 24px; background: #6366f1; color: #ffffff; text-decoration: none; border-radius: 8px; font-size: 14px; font-weight: 600;">%s</a>
                  </p>
                  <p style="font-size: 12px; color: #9ca3af; line-height: 1.6;">%s</p>
                </div>
                """.formatted(intro, desc, url, buttonLabel, footer);

        try {
            sesClient.sendEmail(SendEmailRequest.builder()
                    .source(sesProperties.fromAddress())
                    .destination(Destination.builder().toAddresses(to).build())
                    .message(Message.builder()
                            .subject(Content.builder().data(subject).charset("UTF-8").build())
                            .body(Body.builder()
                                    .text(Content.builder().data(textBody).charset("UTF-8").build())
                                    .html(Content.builder().data(htmlBody).charset("UTF-8").build())
                                    .build())
                            .build())
                    .build());
        } catch (Exception e) {
            log.warn("이메일 발송 실패 (to={}, subject={}): {}", to, subject, e.getMessage());
        }
    }
}
