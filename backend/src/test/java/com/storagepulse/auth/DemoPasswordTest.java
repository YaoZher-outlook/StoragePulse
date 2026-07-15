package com.storagepulse.auth;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import static org.assertj.core.api.Assertions.assertThat;

class DemoPasswordTest {
    @Test
    void seededBcryptHashMatchesDocumentedDemoPassword() {
        String hash = "{bcrypt}$2a$12$8nmQpvhmyXr3zY/kXgAZ3.5i7irWGGB0fY2EREG2Snl01W1f/nXS2";
        assertThat(PasswordEncoderFactories.createDelegatingPasswordEncoder()
                .matches("StoragePulse@2026", hash)).isTrue();
    }
}
