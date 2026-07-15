package com.storagepulse.auth.dto;

import java.util.List;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        String username,
        String email,
        List<String> roles) {
}

