package com.maniayya.wms.auth.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.Locale;

public record LoginRequest(@NotBlank String username, @NotBlank String password) {

    public LoginRequest {
        username = username == null ? null : username.trim().toLowerCase(Locale.ROOT);
    }
}
