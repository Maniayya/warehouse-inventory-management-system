package com.maniayya.wms.user.dto;

import com.maniayya.wms.user.entity.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateUserRequest(@NotNull Role role, @NotNull Boolean active) {
}
