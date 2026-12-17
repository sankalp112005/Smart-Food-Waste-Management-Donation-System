package com.smartfood.dto;

import com.smartfood.model.Role;

public record AuthResponse(
        String token,
        Long id,
        String name,
        String email,
        Role role
) {
}
