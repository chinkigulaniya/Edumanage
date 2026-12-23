package com.example.College_Management.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Dispatches verification OTP codes via real-time Gmail SMTP (JavaMailSender)
 * or configured email/SMS webhooks, with optional dev-preview fallback for tests.
 */
@Service
public class OtpDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(OtpDeliveryService.class);

    private final boolean devPreviewEnabled;
    private final String emailWebhookUrl;
    private final String smsWebhookUrl;
    private final JavaMailSender mailSender;
    private final String mailUsername;
    private final String mailPassword;
    private final String mailFrom;
    private final String brandName;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build();

    /**
     * Legacy/test constructor preserving webhook + dev-preview behavior.
     */
    public OtpDeliveryService(boolean devPreviewEnabled,
                              String emailWebhookUrl,
                              String smsWebhookUrl) {
        this(devPreviewEnabled, emailWebhookUrl, smsWebhookUrl, null, "", "", "", "EduManage School Portal");
    }

    @Autowired
    public OtpDeliveryService(
            @Value("${app.otp.dev-preview:false}") boolean devPreviewEnabled,
            @Value("${app.otp.email-webhook-url:}") String emailWebhookUrl,
            @Value("${app.otp.sms-webhook-url:}") String smsWebhookUrl,
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${spring.mail.password:}") String mailPassword,
            @Value("${app.otp.mail-from:}") String mailFrom,
            @Value("${app.otp.brand-name:EduManage School Portal}") String brandName) {
        this.devPreviewEnabled = devPreviewEnabled;
        this.emailWebhookUrl = emailWebhookUrl == null ? "" : emailWebhookUrl.trim();
        this.smsWebhookUrl = smsWebhookUrl == null ? "" : smsWebhookUrl.trim();
        this.mailSender = mailSender;
        this.mailUsername = mailUsername == null ? "" : mailUsername.trim();
        String rawPass = mailPassword == null ? "" : mailPassword.trim();
        String compactPass = rawPass.replaceAll("\\s+", "");
        if (this.mailSender instanceof JavaMailSenderImpl impl
                && impl.getHost() != null
                && impl.getHost().toLowerCase().contains("gmail.com")) {
            String implPass = impl.getPassword();
            if (implPass != null && !implPass.isEmpty()) {
                String compacted = implPass.replaceAll("\\s+", "");
                if (compacted.length() == 16 && !compacted.equals(implPass)) {
                    impl.setPassword(compacted);
                }
            }
            if (compactPass.length() == 16) rawPass = compactPass;
        }
        this.mailPassword = rawPass;
        String resolvedFrom = (mailFrom == null || mailFrom.isBlank()) ? this.mailUsername : mailFrom.trim();
        this.mailFrom = resolvedFrom;
        this.brandName = (brandName == null || brandName.isBlank()) ? "EduManage School Portal" : brandName.trim();
    }

    public record DeliveryResult(boolean gatewayDispatched, String devPreviewOtp, String failureReason) {
        public DeliveryResult(boolean gatewayDispatched, String devPreviewOtp) {
            this(gatewayDispatched, devPreviewOtp, null);
        }
    }

    public boolean isDevPreviewEnabled() {
        return devPreviewEnabled;
    }

    public boolean isSmtpConfigured() {
        return mailSender != null && !mailUsername.isEmpty() && !mailPassword.isEmpty();
    }

    public boolean isEmailDeliveryConfigured() {
        return isSmtpConfigured() || !emailWebhookUrl.isEmpty();
    }

    public boolean isSmsDeliveryConfigured() {
        return !smsWebhookUrl.isEmpty();
    }

    public DeliveryResult sendOtp(String channel,
                                  String destination,
                                  String recipientName,
                                  String otpCode,
                                  int expiryMinutes) {
        boolean isPhone = "PHONE".equalsIgnoreCase(channel);
        boolean dispatched = false;
        String failureReason = null;

        if (!isPhone) {
            if (isSmtpConfigured()) {
                DispatchAttempt attempt = sendEmailViaSmtp(destination, recipientName, otpCode, expiryMinutes);
                dispatched = attempt.success();
                failureReason = attempt.error();
            }
            if (!dispatched && !emailWebhookUrl.isEmpty()) {
                dispatched = postWebhook(emailWebhookUrl, channel, destination, recipientName, otpCode, expiryMinutes);
                if (!dispatched && failureReason == null) {
                    failureReason = "Email webhook gateway did not accept the OTP request.";
                }
            }
            if (!dispatched && failureReason == null && !isEmailDeliveryConfigured()) {
                failureReason = "Real-time Gmail SMTP is not configured yet. Set MAIL_USERNAME and Gmail App Password (MAIL_PASSWORD).";
            }
        } else {
            if (!smsWebhookUrl.isEmpty()) {
                dispatched = postWebhook(smsWebhookUrl, channel, destination, recipientName, otpCode, expiryMinutes);
                if (!dispatched) {
                    failureReason = "SMS OTP gateway failed to dispatch the message.";
                }
            } else {
                failureReason = "Phone SMS OTP gateway is not configured on this server. Please verify using Email OTP instead.";
            }
        }

        if (devPreviewEnabled) {
            log.info("[OTP-DISPATCH] channel={} destination={} recipient={} dispatched={} devPreview=true",
                    channel, maskDestination(channel, destination), recipientName, dispatched);
        } else {
            log.info("[OTP-DISPATCH] channel={} destination={} dispatched={}",
                    channel, maskDestination(channel, destination), dispatched);
        }

        String preview = devPreviewEnabled ? otpCode : null;
        return new DeliveryResult(dispatched, preview, dispatched ? null : failureReason);
    }

    private record DispatchAttempt(boolean success, String error) {}

    private DispatchAttempt sendEmailViaSmtp(String destination,
                                             String recipientName,
                                             String otpCode,
                                             int expiryMinutes) {
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setFrom(mailFrom, brandName);
            helper.setTo(destination);
            helper.setSubject(brandName + " - Password Reset OTP");

            String safeName = (recipientName == null || recipientName.isBlank()) ? "User" : recipientName.trim();
            String plainText = "Hello " + safeName + ",\n\n"
                    + "Your 6-digit OTP to reset your " + brandName + " password is: " + otpCode + "\n"
                    + "This code expires in " + expiryMinutes + " minutes.\n\n"
                    + "If you did not request a password reset, please ignore this email.";

            String htmlBody = buildHtmlEmail(safeName, otpCode, expiryMinutes);
            helper.setText(plainText, htmlBody);
            mailSender.send(mimeMessage);
            return new DispatchAttempt(true, null);
        } catch (MailAuthenticationException authEx) {
            log.warn("[OTP-DISPATCH] Gmail SMTP authentication failed: {}", authEx.getMessage());
            return new DispatchAttempt(false,
                    "Gmail SMTP authentication failed. Check MAIL_USERNAME and 16-character Google App Password (MAIL_PASSWORD).");
        } catch (Exception ex) {
            log.warn("[OTP-DISPATCH] Gmail SMTP send failed: {}", ex.getMessage());
            return new DispatchAttempt(false,
                    "Could not send OTP email right now. Verify SMTP internet/firewall access and try again.");
        }
    }

    private String buildHtmlEmail(String recipientName, String otpCode, int expiryMinutes) {
        String safeBrand = HtmlUtils.htmlEscape(brandName);
        String safeName = HtmlUtils.htmlEscape(recipientName);
        String safeOtp = HtmlUtils.htmlEscape(otpCode);
        return "<div style=\"font-family:Arial,Helvetica,sans-serif;max-width:520px;margin:0 auto;padding:24px;border:1px solid #e2e8f0;border-radius:14px;background:#ffffff;color:#0f172a;\">"
                + "<div style=\"font-size:18px;font-weight:700;color:#4f46e5;margin-bottom:8px;\">" + safeBrand + "</div>"
                + "<h2 style=\"margin:0 0 12px;font-size:20px;color:#0f172a;\">Password Reset Verification</h2>"
                + "<p style=\"margin:0 0 16px;font-size:14px;line-height:1.5;color:#334155;\">Hello <strong>" + safeName + "</strong>,</p>"
                + "<p style=\"margin:0 0 18px;font-size:14px;line-height:1.5;color:#334155;\">Use the 6-digit verification code below to reset your password:</p>"
                + "<div style=\"text-align:center;margin:20px 0;\">"
                + "<span style=\"display:inline-block;padding:14px 28px;font-size:28px;font-weight:800;letter-spacing:8px;font-family:'Courier New',monospace;color:#1e1b4b;background:#eef2ff;border:1px dashed #6366f1;border-radius:12px;\">" + safeOtp + "</span>"
                + "</div>"
                + "<p style=\"margin:0 0 12px;font-size:13px;color:#475569;\">This OTP expires in <strong>" + expiryMinutes + " minutes</strong>. Never share this code with anyone.</p>"
                + "<hr style=\"border:none;border-top:1px solid #e2e8f0;margin:18px 0;\">"
                + "<p style=\"margin:0;font-size:12px;color:#64748b;\">If you did not request a password reset, you can safely ignore this message.</p>"
                + "</div>";
    }

    private boolean postWebhook(String webhookUrl,
                                String channel,
                                String destination,
                                String recipientName,
                                String otpCode,
                                int expiryMinutes) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("channel", channel);
            body.put("destination", destination);
            body.put("recipientName", recipientName);
            body.put("otp", otpCode);
            body.put("expiresInMinutes", expiryMinutes);
            body.put("message", "Your EduManage verification OTP is " + otpCode
                    + ". It expires in " + expiryMinutes + " minutes.");

            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() >= 200 && response.statusCode() < 300;
        } catch (Exception ex) {
            log.warn("[OTP-DISPATCH] Webhook dispatch failed for channel={}: {}", channel, ex.getMessage());
            return false;
        }
    }

    public static String maskDestination(String channel, String raw) {
        if (raw == null || raw.isBlank()) return "***";
        String val = raw.trim();
        if ("PHONE".equalsIgnoreCase(channel)) {
            if (val.length() <= 4) return "****";
            return "*".repeat(Math.max(2, val.length() - 4)) + val.substring(val.length() - 4);
        }
        int at = val.indexOf('@');
        if (at <= 1) return "***" + (at >= 0 ? val.substring(at) : "");
        return val.charAt(0) + "***" + val.substring(at - 1);
    }
}
