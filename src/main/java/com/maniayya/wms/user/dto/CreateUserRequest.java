package com.maniayya.wms.user.dto;

import com.maniayya.wms.user.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record CreateUserRequest(
        @NotBlank @Pattern(regexp = "^[a-z0-9._-]{3,50}$",
                message = "3-50 characters: letters, digits, dot, dash or underscore")
        String username,

        @NotBlank @Email @Size(max = 120)
        String email,

        /* BCrypt only reads the first 72 bytes, so longer passwords are refused */
        @NotBlank @Size(min = 8, max = 72)
        String password,

        @NotNull
        Role role
) {
    public CreateUserRequest {
        username = username == null ? null : username.trim().toLowerCase(Locale.ROOT);
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
