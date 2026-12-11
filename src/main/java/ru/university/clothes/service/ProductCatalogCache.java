package ru.university.clothes.service;

import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.SimpleKey;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class ProductCatalogCache {
    public static final String NAME = "ProductCatalog";

    private final CacheManager cacheManager;

    public void invalidate() {
        log.debug("Invalidating product catalog cache '{}'", NAME);
        // Evict the same key used by the synchronized, no-argument findAvailable lookup.
        new TransactionAwareCacheDecorator(cacheManager.getCache(NAME)).evict(SimpleKey.EMPTY);
    }
}
