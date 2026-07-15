package com.storagepulse.auth;

import com.storagepulse.shared.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegistrationMailServiceTest {
    @Test
    void demoProfileMayUseExplicitLogDelivery() {
        RegistrationProperties properties = new RegistrationProperties();
        properties.setMailMode("log");
        properties.setCodeTtlSeconds(600);
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("demo");
        RegistrationMailService mail = new RegistrationMailService(properties, environment);

        assertThat(mail.deliveryMode()).isEqualTo("DEVELOPMENT_LOG");
        assertThatCode(() -> mail.send("person@example.com", "123456")).doesNotThrowAnyException();
    }

    @Test
    void productionCannotLogVerificationCodes() {
        RegistrationProperties properties = new RegistrationProperties();
        properties.setMailMode("log");
        RegistrationMailService mail = new RegistrationMailService(properties, new MockEnvironment());

        assertThatThrownBy(mail::deliveryMode)
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("REGISTRATION_MAIL_NOT_CONFIGURED"));
    }
}

