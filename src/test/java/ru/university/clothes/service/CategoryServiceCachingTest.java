package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.server.ResponseStatusException;

import ru.university.clothes.dto.CategoryRequest;
import ru.university.clothes.model.Category;
import ru.university.clothes.repository.CategoryRepository;

/** Проверяет кэш "categories" на реальном Spring-прокси, но без БД: репозиторий замокан. */
@SpringJUnitConfig(CategoryServiceCachingTest.Config.class)
class CategoryServiceCachingTest {
    @Configuration
    @EnableCaching
    static class Config {
        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("categories");
        }

        @Bean
        CategoryRepository categoryRepository() {
            return mock(CategoryRepository.class);
        }

        @Bean
        ProductCatalogCache productCatalogCache() {
            return mock(ProductCatalogCache.class);
        }

        @Bean
        CategoryService categoryService(CategoryRepository repository, ProductCatalogCache catalogCache) {
            return new CategoryService(repository, catalogCache);
        }
    }

    @Autowired
    private CategoryService service;

    @Autowired
    private CategoryRepository repository;

    @Autowired
    private CacheManager cacheManager;

    private final Category coats = Category.builder().id(1L).name("Coats").build();

    @BeforeEach
    void resetState() {
        reset(repository);
        Cache cache = cacheManager.getCache("categories");
        assertThat(cache).isNotNull();
        cache.clear();
        when(repository.findAll()).thenReturn(List.of(coats));
    }

    @Test
    void findAllIsServedFromCacheAfterFirstCall() {
        var first = service.findAll();
        var second = service.findAll();

        assertThat(second).isEqualTo(first);
        verify(repository, times(1)).findAll();
    }

    @Test
    void findByIdIsNotCached() {
        when(repository.findById(1L)).thenReturn(Optional.of(coats));

        service.findById(1L);
        service.findById(1L);

        verify(repository, times(2)).findById(1L);
    }

    @Test
    void createEvictsCachedList() {
        when(repository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service.findAll();

        service.create(new CategoryRequest("Boots"));
        service.findAll();

        verify(repository, times(2)).findAll();
    }

    @Test
    void updateEvictsCachedList() {
        when(repository.findById(1L)).thenReturn(Optional.of(coats));
        when(repository.save(coats)).thenReturn(coats);
        service.findAll();

        service.update(new CategoryRequest("Jackets"), 1L);
        service.findAll();

        verify(repository, times(2)).findAll();
    }

    @Test
    void deleteEvictsCachedList() {
        when(repository.findById(1L)).thenReturn(Optional.of(coats));
        service.findAll();

        service.delete(1L);
        service.findAll();

        verify(repository, times(2)).findAll();
    }

    @Test
    void failedUpdateKeepsCachedList() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        service.findAll();

        assertThatThrownBy(() -> service.update(new CategoryRequest("X"), 99L))
                .isInstanceOf(ResponseStatusException.class);
        service.findAll();

        verify(repository, times(1)).findAll();
    }
}
