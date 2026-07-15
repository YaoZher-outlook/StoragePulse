package com.storagepulse.auth;

import com.storagepulse.shared.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationMailService {
    private final RegistrationProperties properties;
    private final Environment environment;

    public String deliveryMode() {
        String mode = properties.getMailMode().trim().toLowerCase(Locale.ROOT);
        return switch (mode) {
            case "smtp" -> {
                validateSmtpConfiguration();
                yield "SMTP";
            }
            case "log" -> {
                if (!environment.acceptsProfiles(Profiles.of("demo", "dev", "test"))) {
                    throw unavailable("生产环境禁止将验证码写入日志，请配置SMTP或关闭注册功能");
                }
                yield "DEVELOPMENT_LOG";
            }
            default -> throw unavailable("注册邮件尚未配置，请设置SMTP环境变量");
        };
    }

    public void send(String email, String code) {
        String delivery = deliveryMode();
        if ("DEVELOPMENT_LOG".equals(delivery)) {
            log.info("[DEMO ONLY] Registration code for {} is {} (expires in {} seconds)",
                    mask(email), code, properties.getCodeTtlSeconds());
            return;
        }

        try {
            JavaMailSenderImpl sender = smtpSender();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(required("SMTP_FROM"));
            message.setTo(email);
            message.setSubject("StoragePulse 注册验证码");
            message.setText("你的 StoragePulse 注册验证码是：" + code + "\n\n验证码将在 "
                    + properties.getCodeTtlSeconds() / 60 + " 分钟后失效。若非本人操作，请忽略此邮件。");
            sender.send(message);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("Registration email delivery failed for {}: {}", mask(email), ex.getClass().getSimpleName());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "MAIL_DELIVERY_FAILED",
                    "验证码邮件发送失败，请稍后重试");
        }
    }

    private JavaMailSenderImpl smtpSender() {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(required("SMTP_HOST"));
        sender.setPort(integer("SMTP_PORT", 587));
        sender.setUsername(required("SMTP_USERNAME"));
        sender.setPassword(required("SMTP_PASSWORD"));
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());

        Properties mail = sender.getJavaMailProperties();
        mail.setProperty("mail.transport.protocol", environment.getProperty("SMTP_PROTOCOL", "smtp"));
        mail.setProperty("mail.smtp.auth", environment.getProperty("SMTP_AUTH", "true"));
        mail.setProperty("mail.smtp.starttls.enable", environment.getProperty("SMTP_STARTTLS", "true"));
        mail.setProperty("mail.smtp.starttls.required", environment.getProperty("SMTP_STARTTLS_REQUIRED", "false"));
        mail.setProperty("mail.smtp.ssl.enable", environment.getProperty("SMTP_SSL", "false"));
        mail.setProperty("mail.smtp.connectiontimeout", environment.getProperty("SMTP_CONNECTION_TIMEOUT_MS", "5000"));
        mail.setProperty("mail.smtp.timeout", environment.getProperty("SMTP_READ_TIMEOUT_MS", "5000"));
        mail.setProperty("mail.smtp.writetimeout", environment.getProperty("SMTP_WRITE_TIMEOUT_MS", "5000"));
        return sender;
    }

    private void validateSmtpConfiguration() {
        required("SMTP_HOST");
        required("SMTP_USERNAME");
        required("SMTP_PASSWORD");
        required("SMTP_FROM");
    }

    private String required(String key) {
        String value = environment.getProperty(key);
        if (!StringUtils.hasText(value)) {
            throw unavailable("SMTP配置不完整，缺少环境变量 " + key);
        }
        return value.trim();
    }

    private int integer(String key, int fallback) {
        try {
            return Integer.parseInt(environment.getProperty(key, Integer.toString(fallback)));
        } catch (NumberFormatException ex) {
            throw unavailable("SMTP端口配置无效");
        }
    }

    private BusinessException unavailable(String message) {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "REGISTRATION_MAIL_NOT_CONFIGURED", message);
    }

    private String mask(String email) {
        int separator = email.indexOf('@');
        if (separator <= 1) return "***" + email.substring(Math.max(separator, 0));
        return email.charAt(0) + "***" + email.substring(separator);
    }
}

