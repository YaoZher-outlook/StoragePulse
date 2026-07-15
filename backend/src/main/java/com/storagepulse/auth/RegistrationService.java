package com.storagepulse.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.storagepulse.auth.dto.AuthResponse;
import com.storagepulse.auth.dto.CurrentUserResponse;
import com.storagepulse.auth.dto.RegisterRequest;
import com.storagepulse.auth.dto.RegistrationCodeResponse;
import com.storagepulse.shared.BusinessException;
import com.storagepulse.warehouse.domain.SysUser;
import com.storagepulse.warehouse.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RegistrationService {
    private final RegistrationProperties properties;
    private final RegistrationCodeStore codes;
    private final RegistrationMailService mail;
    private final SysUserMapper users;
    private final PasswordEncoder passwordEncoder;
    private final DatabaseUserDetailsService userDetailsService;
    private final JwtService jwtService;

    private final SecureRandom random = new SecureRandom();

    public RegistrationCodeResponse requestCode(String rawEmail) {
        ensureEnabled();
        String email = normalizeEmail(rawEmail);
        String delivery = mail.deliveryMode();
        codes.beginRequest(email);

        // Return the same response for an existing account to avoid an email-enumeration endpoint.
        if (findByEmail(email) == null) {
            String code = "%06d".formatted(random.nextInt(1_000_000));
            codes.save(email, code);
            try {
                mail.send(email, code);
            } catch (RuntimeException ex) {
                codes.rollbackDelivery(email);
                throw ex;
            }
        }

        return new RegistrationCodeResponse(true, properties.getCodeTtlSeconds(),
                properties.getResendCooldownSeconds(), delivery);
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        ensureEnabled();
        String username = request.username().trim();
        String email = normalizeEmail(request.email());

        if (findByUsername(username) != null) {
            throw conflict("USERNAME_ALREADY_EXISTS", "用户名已被使用");
        }
        if (findByEmail(email) != null) {
            throw conflict("EMAIL_ALREADY_EXISTS", "邮箱已注册");
        }

        codes.verify(email, request.verificationCode());

        SysUser account = new SysUser();
        account.setUsername(username);
        account.setEmail(email);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setRole("ADMIN");
        account.setEnabled(true);
        account.setEmailVerifiedAt(LocalDateTime.now());
        try {
            users.insert(account);
        } catch (DuplicateKeyException ex) {
            throw conflict("ACCOUNT_ALREADY_EXISTS", "用户名或邮箱已注册");
        }

        codes.consume(email);
        return authenticationResponse(userDetailsService.loadUserByUsername(username));
    }

    public AuthResponse authenticationResponse(UserDetails user) {
        SysUser account = findByUsername(user.getUsername());
        return new AuthResponse(jwtService.generate(user), "Bearer", jwtService.expirationSeconds(),
                user.getUsername(), account == null ? null : account.getEmail(),
                user.getAuthorities().stream().map(Object::toString).toList());
    }

    public CurrentUserResponse currentUser(UserDetails user, Instant expiresAt) {
        SysUser account = findByUsername(user.getUsername());
        return new CurrentUserResponse(user.getUsername(), account == null ? null : account.getEmail(),
                user.getAuthorities().stream().map(Object::toString).toList(), expiresAt);
    }

    private void ensureEnabled() {
        if (!properties.isEnabled()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "REGISTRATION_DISABLED",
                    "当前环境未启用注册功能");
        }
    }

    private SysUser findByUsername(String username) {
        return users.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
    }

    private SysUser findByEmail(String email) {
        return users.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmail, email));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private BusinessException conflict(String code, String message) {
        return new BusinessException(HttpStatus.CONFLICT, code, message);
    }
}

