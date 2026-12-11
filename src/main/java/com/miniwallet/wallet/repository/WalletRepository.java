package com.miniwallet.wallet.repository;

import com.miniwallet.wallet.domain.Wallet;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    Optional<Wallet> findByUsername(String username);

    boolean existsByUsername(String username);

    List<Wallet> findAllByOrderByCreatedAtAsc();

    /**
     * Loads the wallet with {@code SELECT ... FOR UPDATE}. Every money movement goes through this,
     * so operations on the same wallet run one after another. Two concurrent debits cannot both
     * see the old balance.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.id = :id")
    Optional<Wallet> findByIdForUpdate(@Param("id") UUID id);
}
