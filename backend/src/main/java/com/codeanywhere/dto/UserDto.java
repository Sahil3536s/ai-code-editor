package com.codeanywhere.dto;

import com.codeanywhere.entity.User;
import java.time.Instant;
import java.util.UUID;

public record UserDto(
        UUID id,
        String username,
        String email,
        Instant createdAt
) {
    public static UserDto from(User user) {
        return new UserDto(user.getId(), user.getUsername(), user.getEmail(), user.getCreatedAt());
    }
}
