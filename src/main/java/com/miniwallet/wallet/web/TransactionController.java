package com.miniwallet.wallet.web;

import com.miniwallet.wallet.service.TransactionQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "History and reconciliation")
@RestController
@RequestMapping("/api/v1/wallets/{walletId}")
public class TransactionController {

    private final TransactionQueryService queries;

    public TransactionController(TransactionQueryService queries) {
        this.queries = queries;
    }

    @Operation(summary = "Transaction history", description = "Newest first. Pages are zero-based; size 1-100.")
    @GetMapping("/transactions")
    public PageResponse<TransactionResponse> history(
            @PathVariable UUID walletId,
            @RequestParam(name = "page", defaultValue = "0") @Min(value = 0, message = "must be 0 or more") int page,
            @RequestParam(name = "size", defaultValue = "20")
            @Min(value = 1, message = "must be between 1 and 100")
            @Max(value = 100, message = "must be between 1 and 100") int size) {
        return PageResponse.from(queries.history(walletId, page, size), TransactionResponse::from);
    }

    @Operation(summary = "Reconcile a wallet", description = """
            Checks that the stored balance equals credits minus debits and the latest entry's \
            balanceAfter, that every entry's balanceAfter follows from the previous one, and that \
            every transfer leg has its matching opposite leg.""")
    @GetMapping("/reconciliation")
    public ReconciliationResponse reconciliation(@PathVariable UUID walletId) {
        return ReconciliationResponse.from(queries.reconcile(walletId));
    }
}
