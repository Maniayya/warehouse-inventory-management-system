package com.maniayya.wms.auth.dto;

import com.maniayya.wms.user.entity.Role;

/** Send the token on later calls as: Authorization: Bearer &lt;accessToken&gt; */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        String username,
        Role role
) {
}
