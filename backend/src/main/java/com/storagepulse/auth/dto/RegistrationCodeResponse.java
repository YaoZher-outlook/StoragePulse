package com.storagepulse.auth.dto;

public record RegistrationCodeResponse(
        boolean accepted,
        long expiresIn,
        long retryAfter,
        String delivery) {
}

