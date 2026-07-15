package com.storagepulse.auth;

import com.storagepulse.shared.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;

@Service
@RequiredArgsConstructor
public class RegistrationCodeStore {
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String KEY_PREFIX = "sp:auth:register:";

    private final StringRedisTemplate redis;
    private final RegistrationProperties properties;

    public void beginRequest(String email) {
        try {
            Boolean accepted = redis.opsForValue().setIfAbsent(
                    cooldownKey(email), "1", Duration.ofSeconds(properties.getResendCooldownSeconds()));
            if (!Boolean.TRUE.equals(accepted)) {
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "VERIFICATION_CODE_RATE_LIMITED",
                        "验证码发送过于频繁，请稍后再试");
            }
        } catch (DataAccessException ex) {
            throw redisUnavailable(ex);
        }
    }

    public void save(String email, String code) {
        try {
            redis.opsForValue().set(codeKey(email), codeHash(email, code),
                    Duration.ofSeconds(properties.getCodeTtlSeconds()));
            redis.delete(attemptKey(email));
        } catch (DataAccessException ex) {
            throw redisUnavailable(ex);
        }
    }

    public void verify(String email, String code) {
        try {
            String expected = redis.opsForValue().get(codeKey(email));
            if (expected == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "VERIFICATION_CODE_EXPIRED",
                        "验证码不存在或已过期，请重新获取");
            }

            Long attempts = redis.opsForValue().increment(attemptKey(email));
            if (attempts != null && attempts == 1) {
                redis.expire(attemptKey(email), Duration.ofSeconds(properties.getCodeTtlSeconds()));
            }
            if (attempts != null && attempts > properties.getMaxVerifyAttempts()) {
                redis.delete(codeKey(email));
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "VERIFICATION_CODE_ATTEMPTS_EXCEEDED",
                        "验证码尝试次数过多，请重新获取");
            }

            byte[] supplied = codeHash(email, code).getBytes(StandardCharsets.US_ASCII);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), supplied)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "VERIFICATION_CODE_INVALID", "验证码错误");
            }
        } catch (DataAccessException ex) {
            throw redisUnavailable(ex);
        }
    }

    public void consume(String email) {
        try {
            redis.delete(codeKey(email));
            redis.delete(attemptKey(email));
        } catch (DataAccessException ex) {
            // Registration has already succeeded; stale verification data will expire automatically.
        }
    }

    public void rollbackDelivery(String email) {
        try {
            redis.delete(codeKey(email));
            redis.delete(attemptKey(email));
            redis.delete(cooldownKey(email));
        } catch (DataAccessException ignored) {
            // Keep the original mail delivery failure visible to the caller.
        }
    }

    private String codeKey(String email) {
        return KEY_PREFIX + identityHash(email) + ":code";
    }

    private String cooldownKey(String email) {
        return KEY_PREFIX + identityHash(email) + ":cooldown";
    }

    private String attemptKey(String email) {
        return KEY_PREFIX + identityHash(email) + ":attempts";
    }

    private String identityHash(String email) {
        return hmac("identity:" + email);
    }

    private String codeHash(String email, String code) {
        return hmac("code:" + email + ":" + code);
    }

    private String hmac(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(properties.getCodePepper().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash registration verification data", ex);
        }
    }

    private BusinessException redisUnavailable(DataAccessException cause) {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "VERIFICATION_STORE_UNAVAILABLE",
                "验证码服务暂时不可用，请稍后再试");
    }
}

