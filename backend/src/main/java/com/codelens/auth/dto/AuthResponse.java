package com.codelens.auth.dto;

import com.codelens.user.User;
import java.util.UUID;

public record AuthResponse(String accessToken, long expiresInSeconds, UserDto user) {

    public record UserDto(UUID id, String email, String username) {

        public static UserDto from(User user) {
            return new UserDto(user.getId(), user.getEmail(), user.getUsername());
        }
    }
}
