package com.storagepulse.auth;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {
    private final JwtService jwt = new JwtService(
            "UnitTestJwtSecretThatIsDefinitelyLongerThanThirtyTwoBytes", 7200);

    @Test
    void signsAndValidatesUserAndExpiration() {
        UserDetails user = User.withUsername("operator").password("unused").roles("ADMIN").build();

        String token = jwt.generate(user);

        assertThat(jwt.username(token)).isEqualTo("operator");
        assertThat(jwt.valid(token, user)).isTrue();
        assertThat(jwt.expiresAt(token)).isAfter(Instant.now().plusSeconds(7100));
    }

    @Test
    void rejectsTamperedSignature() {
        UserDetails user = User.withUsername("operator").password("unused").roles("ADMIN").build();
        String token = jwt.generate(user);
        String tampered = token.substring(0, token.length() - 1) + (token.endsWith("a") ? "b" : "a");

        assertThatThrownBy(() -> jwt.username(tampered)).isInstanceOf(JwtException.class);
    }
}

