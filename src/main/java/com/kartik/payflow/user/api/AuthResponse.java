package com.kartik.payflow.user.api;

public record AuthResponse(
        String accessToken,
        String tokenType
) {
}