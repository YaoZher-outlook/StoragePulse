package com.storagepulse.auth;

import com.storagepulse.shared.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationCodeStoreTest {
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> values;

    private RegistrationCodeStore store;

    @BeforeEach
    void setUp() {
        RegistrationProperties properties = new RegistrationProperties();
        properties.setCodePepper("UnitTestRegistrationPepperLongerThanThirtyTwoBytes");
        properties.setCodeTtlSeconds(600);
        properties.setResendCooldownSeconds(60);
        properties.setMaxVerifyAttempts(5);
        store = new RegistrationCodeStore(redis, properties);
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void storesOnlyHashAndAcceptsMatchingCode() {
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        store.save("person@example.com", "123456");
        verify(values).set(anyString(), hash.capture(), any(Duration.class));
        assertThat(hash.getValue()).doesNotContain("123456");

        when(values.get(anyString())).thenReturn(hash.getValue());
        when(values.increment(anyString())).thenReturn(1L);
        assertThatCode(() -> store.verify("person@example.com", "123456")).doesNotThrowAnyException();
    }

    @Test
    void rejectsIncorrectCodeWithStableBusinessCode() {
        when(values.get(anyString())).thenReturn("different-hash");
        when(values.increment(anyString())).thenReturn(1L);

        assertThatThrownBy(() -> store.verify("person@example.com", "654321"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("VERIFICATION_CODE_INVALID"));
    }

    @Test
    void enforcesResendCooldown() {
        when(values.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        assertThatThrownBy(() -> store.beginRequest("person@example.com"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("VERIFICATION_CODE_RATE_LIMITED"));
    }
}

