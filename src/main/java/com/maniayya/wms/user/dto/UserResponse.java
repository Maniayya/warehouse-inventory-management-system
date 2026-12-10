package com.maniayya.wms.user.dto;

import com.maniayya.wms.user.entity.Role;

import java.time.Instant;

/** Never contains the password hash. */
public record UserResponse(
        Long id,
        String username,
        String email,
        Role role,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
