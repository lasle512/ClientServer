package ru.university.clothes.service;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.CategoryRequest;
import ru.university.clothes.dto.CategoryResponse;
import ru.university.clothes.model.Category;
import ru.university.clothes.repository.CategoryRepository;

@Service 
@RequiredArgsConstructor 
@Slf4j
public class CategoryService {

    private final CategoryRepository repository;
    private final ProductCatalogCache productCatalogCache;

    @Cacheable (cacheNames = "categories", key = "'all'")
    public List<CategoryResponse> findAll() {
        log.debug("Loading categories from DB (cache miss)");
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    public CategoryResponse findById(Long id) {
        log.debug("Fetching category: id={}", id);
        return toResponse(getEntity(id));
    }

    @CacheEvict (cacheNames = "categories", allEntries = true)
    public CategoryResponse create(CategoryRequest request) {
        Category category = Category.builder().name(request.name()).build();
        Category saved = repository.save(category);
        log.info("Category created: id={}, name={}", saved.getId(), saved.getName());
        return toResponse(saved);
    }

    @CacheEvict (cacheNames = "categories", allEntries = true)
    public CategoryResponse update(CategoryRequest request, Long id) {
        Category category = getEntity(id);
        category.setName(request.name());
        Category saved = repository.save(category);
        log.info("Category updated: id={}, name={}", saved.getId(), saved.getName());
        productCatalogCache.invalidate();
        return toResponse(saved);
    }

    @CacheEvict (cacheNames = "categories", allEntries = true)
    public void delete(Long id) {
        log.info("Deleting category: id={}", id);
        repository.delete(getEntity(id));
    }

    private Category getEntity(Long id) {
        return repository.findById(id).orElseThrow(
            () -> {
                log.warn("Category not found: id={}", id);
                return new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found");
            });
    }

    private CategoryResponse toResponse(Category category) {
        return new CategoryResponse(category.getId(), category.getName());
    }

}
