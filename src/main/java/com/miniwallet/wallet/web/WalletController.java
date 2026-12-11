package com.miniwallet.wallet.web;

import com.miniwallet.wallet.domain.Wallet;
import com.miniwallet.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Wallets")
@RestController
@RequestMapping("/api/v1/wallets")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @Operation(summary = "Create a wallet", description = "Usernames are unique, case-insensitive. 409 USERNAME_TAKEN if taken.")
    @PostMapping
    public ResponseEntity<WalletResponse> create(@Valid @RequestBody CreateWalletRequest request) {
        Wallet wallet = walletService.create(request.username(), request.fullName());
        return ResponseEntity.created(URI.create("/api/v1/wallets/" + wallet.getId()))
                .body(WalletResponse.from(wallet));
    }

    @Operation(summary = "List wallets", description = "Oldest first.")
    @GetMapping
    public List<WalletResponse> list() {
        return walletService.findAll().stream().map(WalletResponse::from).toList();
    }

    @Operation(summary = "Get a wallet by id")
    @GetMapping("/{walletId}")
    public WalletResponse getById(@PathVariable UUID walletId) {
        return WalletResponse.from(walletService.getById(walletId));
    }

    @Operation(summary = "Get a wallet by username", description = "Case-insensitive.")
    @GetMapping("/by-username/{username}")
    public WalletResponse getByUsername(@PathVariable String username) {
        return WalletResponse.from(walletService.getByUsername(username));
    }
}
