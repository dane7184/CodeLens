package com.codelens.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Email is required.")
        @Email(message = "Enter a valid email address.")
        @Size(max = 254, message = "Email is too long.")
        String email,

        @NotBlank(message = "Username is required.")
        @Size(min = 3, max = 40, message = "Username must be 3 to 40 characters.")
        @Pattern(regexp = "^[A-Za-z0-9_.-]+$",
                message = "Username may contain letters, numbers, dots, dashes and underscores.")
        String username,

        // BCrypt only reads the first 72 bytes, so longer passwords are rejected
        // rather than silently truncated.
        @NotBlank(message = "Password is required.")
        @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters.")
        String password) {
}
