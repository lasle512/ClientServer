package ru.university.clothes.service;

import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.SimpleKey;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ProductCatalogCache {
    public static final String NAME = "ProductCatalog";

    private final CacheManager cacheManager;

    public void invalidate() {
        // Evict the same key used by the synchronized, no-argument findAvailable lookup.
        new TransactionAwareCacheDecorator(cacheManager.getCache(NAME)).evict(SimpleKey.EMPTY);
    }
}
