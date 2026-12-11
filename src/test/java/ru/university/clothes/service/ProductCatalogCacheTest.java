package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.interceptor.SimpleKey;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ProductCatalogCacheTest {
    private final ConcurrentMapCacheManager cacheManager = new ConcurrentMapCacheManager(ProductCatalogCache.NAME);
    private final ProductCatalogCache catalogCache = new ProductCatalogCache(cacheManager);

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private Cache cache() {
        Cache cache = cacheManager.getCache(ProductCatalogCache.NAME);
        assertThat(cache).isNotNull();
        return cache;
    }

    @Test
    void evictsAvailableListImmediatelyOutsideTransaction() {
        cache().put(SimpleKey.EMPTY, "available");
        cache().put("other", "kept");

        catalogCache.invalidate();

        assertThat(cache().get(SimpleKey.EMPTY)).isNull();
        assertThat(cache().get("other")).isNotNull();
    }

    @Test
    void doesNothingWhenCacheIsAlreadyEmpty() {
        catalogCache.invalidate();

        assertThat(cache().get(SimpleKey.EMPTY)).isNull();
    }

    @Test
    void waitsForCommitInsideTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        cache().put(SimpleKey.EMPTY, "available");

        catalogCache.invalidate();
        assertThat(cache().get(SimpleKey.EMPTY)).as("до коммита кэш не трогаем").isNotNull();

        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCommit();
            synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        }
        assertThat(cache().get(SimpleKey.EMPTY)).as("после коммита кэш сброшен").isNull();
    }

    @Test
    void keepsCacheWhenTransactionRollsBack() {
        TransactionSynchronizationManager.initSynchronization();
        cache().put(SimpleKey.EMPTY, "available");

        catalogCache.invalidate();
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }

        assertThat(cache().get(SimpleKey.EMPTY)).isNotNull();
    }
}
