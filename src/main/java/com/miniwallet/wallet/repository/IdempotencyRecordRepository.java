package com.miniwallet.wallet.repository;

import com.miniwallet.wallet.domain.IdempotencyRecord;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord> findByWalletIdAndIdempotencyKey(UUID walletId, String idempotencyKey);
}
