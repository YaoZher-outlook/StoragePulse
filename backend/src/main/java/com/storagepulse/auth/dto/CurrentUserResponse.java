package com.storagepulse.auth.dto;

import java.time.Instant;
import java.util.List;

public record CurrentUserResponse(
        String username,
        String email,
        List<String> roles,
        Instant expiresAt) {
}

