package com.miniwallet.wallet.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateWalletRequest(
        @NotNull(message = "is required")
        @Pattern(regexp = "^[A-Za-z0-9_]{3,30}$",
                message = "must be 3-30 characters: letters, numbers or underscores")
        String username,

        @NotBlank(message = "is required")
        @Size(max = 100, message = "must be at most 100 characters")
        String fullName) {
}
