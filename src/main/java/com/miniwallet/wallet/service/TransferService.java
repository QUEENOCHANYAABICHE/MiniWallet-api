package com.miniwallet.wallet.service;

import com.miniwallet.wallet.domain.Transaction;
import com.miniwallet.wallet.domain.Wallet;
import com.miniwallet.wallet.repository.TransactionRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves money between two wallets in one database transaction: a TRANSFER_OUT entry on the source
 * and a TRANSFER_IN entry on the destination, linked by a shared transfer id. The Idempotency-Key
 * is scoped to the source wallet.
 */
@Service
public class TransferService {

    private final WalletService walletService;
    private final TransactionRepository transactions;
    private final IdempotentExecutor idempotent;
    private final Clock clock;

    public TransferService(WalletService walletService,
                           TransactionRepository transactions,
                           IdempotentExecutor idempotent,
                           Clock clock) {
        this.walletService = walletService;
        this.transactions = transactions;
        this.idempotent = idempotent;
        this.clock = clock;
    }

    /** On success the outcome carries the source wallet's TRANSFER_OUT entry. */
    @Transactional
    public OperationOutcome transfer(TransferCommand command) {
        if (command.sourceWalletId().equals(command.destinationWalletId())) {
            throw new SelfTransferException();
        }

        LockedPair pair = lockInConsistentOrder(command.sourceWalletId(), command.destinationWalletId());
        Wallet source = pair.source();
        Wallet destination = pair.destination();

        return idempotent.execute(command.idempotencyRequest(), source, () -> {
            UUID transferId = UUID.randomUUID();
            Instant now = clock.instant();
            Transaction out = source.transferOut(command.amount(), destination, transferId,
                    command.description(), command.idempotencyKey(), now);
            Transaction in = destination.transferIn(command.amount(), source, transferId,
                    command.description(), now);
            Transaction savedOut = transactions.save(out);
            transactions.save(in);
            return savedOut;
        }, destination);
    }

    /**
     * Always locks the lower id first. If A→B and B→A run at the same time, both wait on the same
     * first row instead of each holding one lock and waiting for the other (a deadlock).
     */
    private LockedPair lockInConsistentOrder(UUID sourceId, UUID destinationId) {
        boolean sourceFirst = sourceId.compareTo(destinationId) < 0;
        Wallet first = walletService.lockForUpdate(sourceFirst ? sourceId : destinationId);
        Wallet second = walletService.lockForUpdate(sourceFirst ? destinationId : sourceId);
        return sourceFirst ? new LockedPair(first, second) : new LockedPair(second, first);
    }

    private record LockedPair(Wallet source, Wallet destination) {
    }
}
