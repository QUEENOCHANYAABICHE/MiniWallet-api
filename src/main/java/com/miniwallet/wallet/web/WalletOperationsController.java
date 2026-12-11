package com.miniwallet.wallet.web;

import com.miniwallet.shared.web.IdempotencyHeaders;
import com.miniwallet.wallet.service.OperationOutcome;
import com.miniwallet.wallet.service.TransferService;
import com.miniwallet.wallet.service.WalletOperationsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints that move money. Each one requires an {@code Idempotency-Key} header. A replay returns
 * the original outcome (the 201 transaction, or the original 422 rejection) with
 * {@code Idempotent-Replayed: true}.
 */
@Tag(name = "Money movements", description = "Idempotent fund, card debit and transfer operations")
@ApiResponse(responseCode = "400", description = "Invalid amount, card, header or body (VALIDATION_FAILED, MALFORMED_REQUEST)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "404", description = "Wallet not found (WALLET_NOT_FOUND)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "409", description = "Wallet busy; retry with the same Idempotency-Key (CONFLICT)",
        content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
@RestController
@RequestMapping("/api/v1/wallets/{walletId}")
public class WalletOperationsController {

    private static final String KEY_DESCRIPTION =
            "Client-generated unique key for this submission (1-100 chars). Reuse it only to retry the same request.";

    private final WalletOperationsService operations;
    private final TransferService transfers;

    public WalletOperationsController(WalletOperationsService operations, TransferService transfers) {
        this.operations = operations;
        this.transfers = transfers;
    }

    @Operation(summary = "Fund a wallet", responses = {
            @ApiResponse(responseCode = "201", description = "Funded (or replayed)"),
            @ApiResponse(responseCode = "422", description = "IDEMPOTENCY_KEY_REUSED",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))})
    @PostMapping("/fund")
    public ResponseEntity<TransactionResponse> fund(
            @PathVariable UUID walletId,
            @Parameter(description = KEY_DESCRIPTION)
            @RequestHeader(IdempotencyHeaders.KEY) @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody FundRequest request) {
        return respond(operations.fund(request.toCommand(walletId, idempotencyKey)));
    }

    @Operation(summary = "Debit a wallet for a merchant card payment", responses = {
            @ApiResponse(responseCode = "201", description = "Debited (or replayed)"),
            @ApiResponse(responseCode = "422",
                    description = "INSUFFICIENT_FUNDS, DAILY_DEBIT_LIMIT_EXCEEDED or IDEMPOTENCY_KEY_REUSED",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))})
    @PostMapping("/debit")
    public ResponseEntity<TransactionResponse> debit(
            @PathVariable UUID walletId,
            @Parameter(description = KEY_DESCRIPTION)
            @RequestHeader(IdempotencyHeaders.KEY) @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody DebitRequest request) {
        return respond(operations.debit(request.toCommand(walletId, idempotencyKey)));
    }

    @Operation(summary = "Transfer to another wallet", description = "Returns the source wallet's TRANSFER_OUT entry.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Transferred (or replayed)"),
                    @ApiResponse(responseCode = "422",
                            description = "INSUFFICIENT_FUNDS, SELF_TRANSFER or IDEMPOTENCY_KEY_REUSED",
                            content = @Content(mediaType = "application/problem+json",
                                    schema = @Schema(implementation = ProblemDetail.class)))})
    @PostMapping("/transfers")
    public ResponseEntity<TransactionResponse> transfer(
            @PathVariable UUID walletId,
            @Parameter(description = KEY_DESCRIPTION)
            @RequestHeader(IdempotencyHeaders.KEY) @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        return respond(transfers.transfer(request.toCommand(walletId, idempotencyKey)));
    }

    /** A rejected outcome is thrown here and rendered by {@code ApiExceptionHandler} as a 422. */
    private static ResponseEntity<TransactionResponse> respond(OperationOutcome outcome) {
        TransactionResponse body = TransactionResponse.from(outcome.orThrow());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(IdempotencyHeaders.REPLAYED, String.valueOf(outcome.replayed()))
                .body(body);
    }
}
