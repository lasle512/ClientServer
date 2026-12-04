package ru.university.clothes.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class StockLedgerLock {
    // Shared writers can run concurrently. A snapshot waits for their commits before it reads the journal.
    private static final long LOCK_KEY = 0x434C4F54484553L;

    private final JdbcTemplate jdbc;

    public void writing() {
        jdbc.execute("select pg_advisory_xact_lock_shared(" + LOCK_KEY + ")");
    }

    public void snapshot() {
        jdbc.execute("select pg_advisory_xact_lock(" + LOCK_KEY + ")");
    }
}
