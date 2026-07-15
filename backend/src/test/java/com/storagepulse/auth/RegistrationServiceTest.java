package com.storagepulse.auth;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.storagepulse.auth.dto.AuthResponse;
import com.storagepulse.auth.dto.RegisterRequest;
import com.storagepulse.auth.dto.RegistrationCodeResponse;
import com.storagepulse.warehouse.domain.SysUser;
import com.storagepulse.warehouse.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {
    @Mock RegistrationCodeStore codes;
    @Mock RegistrationMailService mail;
    @Mock SysUserMapper users;
    @Mock PasswordEncoder passwordEncoder;
    @Mock DatabaseUserDetailsService userDetailsService;
    @Mock JwtService jwtService;

    private RegistrationService service;

    @BeforeEach
    void setUp() {
        RegistrationProperties properties = new RegistrationProperties();
        properties.setEnabled(true);
        properties.setCodeTtlSeconds(600);
        properties.setResendCooldownSeconds(60);
        service = new RegistrationService(properties, codes, mail, users, passwordEncoder,
                userDetailsService, jwtService);
    }

    @Test
    void sendsSixDigitCodeForNormalizedEmail() {
        when(mail.deliveryMode()).thenReturn("DEVELOPMENT_LOG");
        when(users.selectOne(any(Wrapper.class))).thenReturn(null);

        RegistrationCodeResponse response = service.requestCode(" Person@Example.COM ");

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(codes).beginRequest("person@example.com");
        verify(codes).save(org.mockito.ArgumentMatchers.eq("person@example.com"), code.capture());
        verify(mail).send("person@example.com", code.getValue());
        assertThat(code.getValue()).matches("\\d{6}");
        assertThat(response.accepted()).isTrue();
        assertThat(response.delivery()).isEqualTo("DEVELOPMENT_LOG");
    }

    @Test
    void createsVerifiedAccountAndReturnsSignedToken() {
        SysUser saved = new SysUser();
        saved.setUsername("operator_01");
        saved.setEmail("person@example.com");
        when(users.selectOne(any(Wrapper.class))).thenReturn(null, null, saved);
        when(passwordEncoder.encode("Warehouse2026")).thenReturn("{bcrypt}encoded");
        when(userDetailsService.loadUserByUsername("operator_01"))
                .thenReturn(User.withUsername("operator_01").password("unused").roles("ADMIN").build());
        when(jwtService.generate(any())).thenReturn("signed.jwt.token");
        when(jwtService.expirationSeconds()).thenReturn(7200L);

        AuthResponse response = service.register(new RegisterRequest(
                "operator_01", "Person@Example.com", "Warehouse2026", "123456"));

        ArgumentCaptor<SysUser> account = ArgumentCaptor.forClass(SysUser.class);
        verify(codes).verify("person@example.com", "123456");
        verify(users).insert(account.capture());
        verify(codes).consume("person@example.com");
        assertThat(account.getValue().getEmail()).isEqualTo("person@example.com");
        assertThat(account.getValue().getPasswordHash()).isEqualTo("{bcrypt}encoded");
        assertThat(account.getValue().getEmailVerifiedAt()).isNotNull();
        assertThat(response.accessToken()).isEqualTo("signed.jwt.token");
        assertThat(response.email()).isEqualTo("person@example.com");
    }
}

