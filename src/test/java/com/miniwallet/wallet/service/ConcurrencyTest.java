package com.miniwallet.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.miniwallet.shared.money.Money;
import com.miniwallet.support.IntegrationTest;
import com.miniwallet.wallet.domain.CardDetails;
import com.miniwallet.wallet.repository.TransactionRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;

/**
 * Runs real concurrent requests against the database. A start gate releases all threads at
 * once to make the race as tight as possible.
 */
@IntegrationTest
class ConcurrencyTest {

    @Autowired
    WalletService wallets;
    @Autowired
    WalletOperationsService operations;
    @Autowired
    TransferService transfers;
    @Autowired
    TransactionRepository transactions;

    // --- Required test 3 -------------------------------------------------------------------

    @Test
    void twoConcurrentDebitsCannotOverdrawTheWallet() throws Exception {
        UUID walletId = fundedWallet("100.00");
        // Each fits the balance alone (70 <= 100) but not together (140 > 100).
        Callable<String> debit70 = () -> outcome(() -> operations.debit(new DebitCommand(
                walletId, UUID.randomUUID().toString(), Money.ofNaira("70.00"),
                new CardDetails("Spar", "1234"), null)));

        List<String> outcomes = runConcurrently(List.of(debit70, debit70));

        assertThat(outcomes).containsExactlyInAnyOrder("OK", "INSUFFICIENT_FUNDS");
        assertThat(wallets.getById(walletId).balance()).isEqualTo(Money.ofNaira("30.00"));
    }

    @Test
    void manyConcurrentDebitsNeverOverdraw() throws Exception {
        UUID walletId = fundedWallet("100.00");
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> outcome(() -> operations.debit(new DebitCommand(
                    walletId, UUID.randomUUID().toString(), Money.ofNaira("15.00"),
                    new CardDetails("Spar", "1234"), null))));
        }

        List<String> outcomes = runConcurrently(tasks);

        assertThat(outcomes).filteredOn("OK"::equals).hasSize(6); // 6 * 15 = 90 <= 100 < 105
        assertThat(wallets.getById(walletId).balance()).isEqualTo(Money.ofNaira("10.00"));
    }

    @Test
    void concurrentRetriesWithTheSameKeyMoveMoneyOnce() throws Exception {
        UUID walletId = wallets.create("u_" + shortId(), "Retry Test").getId();
        String key = UUID.randomUUID().toString();
        List<Callable<String>> retries = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            retries.add(() -> outcome(() -> operations.fund(
                    new FundCommand(walletId, key, Money.ofNaira("25.00"), "same submission"))));
        }

        List<String> outcomes = runConcurrently(retries);

        assertThat(outcomes).containsOnly("OK");
        assertThat(wallets.getById(walletId).balance()).isEqualTo(Money.ofNaira("25.00"));
        assertThat(transactions.findByWalletId(walletId, Pageable.unpaged()).getTotalElements()).isEqualTo(1);
    }

    @Test
    void opposingConcurrentTransfersDoNotDeadlockAndConserveMoney() throws Exception {
        UUID a = fundedWallet("1000.00");
        UUID b = fundedWallet("1000.00");
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> outcome(() -> transfers.transfer(
                    new TransferCommand(a, b, UUID.randomUUID().toString(), Money.ofNaira("10.00"), null))));
            tasks.add(() -> outcome(() -> transfers.transfer(
                    new TransferCommand(b, a, UUID.randomUUID().toString(), Money.ofNaira("7.00"), null))));
        }

        List<String> outcomes = runConcurrently(tasks);

        assertThat(outcomes).containsOnly("OK");
        assertThat(wallets.getById(a).balance()).isEqualTo(Money.ofNaira("970.00"));
        assertThat(wallets.getById(b).balance()).isEqualTo(Money.ofNaira("1030.00"));
    }

    @Test
    void concurrentDebitsCannotTogetherExceedTheDailyLimit() throws Exception {
        UUID walletId = fundedWallet("1000000.00");
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> outcome(() -> operations.debit(new DebitCommand(
                    walletId, UUID.randomUUID().toString(), Money.ofNaira("60000.00"),
                    new CardDetails("Spar", "1234"), null))));
        }

        List<String> outcomes = runConcurrently(tasks);

        // 3 * 60,000 = 180,000 fits under 200,000; a 4th would make 240,000.
        assertThat(outcomes).filteredOn("OK"::equals).hasSize(3);
        assertThat(outcomes).filteredOn("DAILY_DEBIT_LIMIT_EXCEEDED"::equals).hasSize(5);
        assertThat(wallets.getById(walletId).balance()).isEqualTo(Money.ofNaira("820000.00"));
    }

    @Test
    void concurrentSignupsForTheSameUsernameCreateOneWallet() throws Exception {
        String username = "u_" + shortId();
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> {
                try {
                    wallets.create(username, "Racer");
                    return "OK";
                } catch (UsernameTakenException e) {
                    return "USERNAME_TAKEN";
                }
            });
        }

        List<String> outcomes = runConcurrently(tasks);

        assertThat(outcomes).filteredOn("OK"::equals).hasSize(1);
        assertThat(outcomes).filteredOn("USERNAME_TAKEN"::equals).hasSize(9);
    }

    private UUID fundedWallet(String amount) {
        UUID id = wallets.create("u_" + shortId(), "Concurrency Test").getId();
        operations.fund(new FundCommand(id, UUID.randomUUID().toString(), Money.ofNaira(amount), null));
        return id;
    }

    private static String outcome(Supplier<OperationOutcome> action) {
        OperationOutcome outcome = action.get();
        return outcome.rejection() == null ? "OK" : outcome.rejection().code().name();
    }

    private static List<String> runConcurrently(List<Callable<String>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch startGate = new CountDownLatch(1);
        try {
            List<Future<String>> futures = new ArrayList<>();
            for (Callable<String> task : tasks) {
                futures.add(pool.submit(() -> {
                    startGate.await();
                    return task.call();
                }));
            }
            startGate.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static String shortId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
