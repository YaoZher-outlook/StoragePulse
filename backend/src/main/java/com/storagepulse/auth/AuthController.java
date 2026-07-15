package com.storagepulse.auth;

import com.storagepulse.auth.dto.AuthResponse;
import com.storagepulse.auth.dto.CurrentUserResponse;
import com.storagepulse.auth.dto.LoginRequest;
import com.storagepulse.auth.dto.RegisterRequest;
import com.storagepulse.auth.dto.RegistrationCodeRequest;
import com.storagepulse.auth.dto.RegistrationCodeResponse;
import com.storagepulse.shared.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthenticationManager authenticationManager;
    private final RegistrationService registrationService;
    private final JwtService jwtService;

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        return registrationService.authenticationResponse((UserDetails) auth.getPrincipal());
    }

    @PostMapping("/register/code")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RegistrationCodeResponse requestRegistrationCode(
            @Valid @RequestBody RegistrationCodeRequest request) {
        return registrationService.requestCode(request.email());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return registrationService.register(request);
    }

    @GetMapping("/me")
    public CurrentUserResponse me(@AuthenticationPrincipal UserDetails user, HttpServletRequest request) {
        return registrationService.currentUser(user, jwtService.expiresAt(bearerToken(request)));
    }

    private String bearerToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "请先登录");
        }
        return authorization.substring(7);
    }
}
