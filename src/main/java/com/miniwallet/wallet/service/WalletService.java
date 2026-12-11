package com.miniwallet.wallet.service;

import com.miniwallet.wallet.domain.Wallet;
import com.miniwallet.wallet.repository.WalletRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {

    private final WalletRepository wallets;
    private final Clock clock;

    public WalletService(WalletRepository wallets, Clock clock) {
        this.wallets = wallets;
        this.clock = clock;
    }

    @Transactional
    public Wallet create(String username, String fullName) {
        String normalized = Wallet.normalizeUsername(username);
        if (wallets.existsByUsername(normalized)) {
            throw new UsernameTakenException(normalized);
        }
        try {
            return wallets.saveAndFlush(Wallet.open(normalized, fullName, clock.instant()));
        } catch (DataIntegrityViolationException raceLost) {
            // Another request created the same username between our check and our insert;
            // the unique constraint is the real guarantee.
            throw new UsernameTakenException(normalized);
        }
    }

    @Transactional(readOnly = true)
    public List<Wallet> findAll() {
        return wallets.findAllByOrderByCreatedAtAsc();
    }

    @Transactional(readOnly = true)
    public Wallet getById(UUID id) {
        return wallets.findById(id).orElseThrow(() -> WalletNotFoundException.byId(id));
    }

    @Transactional(readOnly = true)
    public Wallet getByUsername(String username) {
        String normalized = Wallet.normalizeUsername(username);
        return wallets.findByUsername(normalized)
                .orElseThrow(() -> WalletNotFoundException.byUsername(normalized));
    }

    @Transactional(readOnly = true)
    public void ensureExists(UUID id) {
        if (!wallets.existsById(id)) {
            throw WalletNotFoundException.byId(id);
        }
    }

    /**
     * Loads and row-locks a wallet for the rest of the caller's transaction. It must run inside an
     * existing transaction, because a lock that is released at once protects nothing.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Wallet lockForUpdate(UUID id) {
        return wallets.findByIdForUpdate(id).orElseThrow(() -> WalletNotFoundException.byId(id));
    }
}
