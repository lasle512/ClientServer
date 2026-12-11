package ru.university.clothes.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.api.ProductApi.CategoryApi;
import ru.university.clothes.dto.CategoryRequest;
import ru.university.clothes.dto.CategoryResponse;
import ru.university.clothes.service.CategoryService;

@RequiredArgsConstructor
@RestController
@Slf4j
public class CategoryController implements CategoryApi {
    private final CategoryService service;

    @Override
    public List<CategoryResponse> getAll() {
        log.debug("GET /api/categories");
        return service.findAll();
    }

    @Override
    public CategoryResponse get(Long id) {
        log.debug("GET /api/categories/{}", id);
        return service.findById(id);
    }

    @Override
    public CategoryResponse create(CategoryRequest request) {
        log.debug("POST /api/categories");
        return service.create(request);
    }

    @Override
    public CategoryResponse update(CategoryRequest request, Long id) {
        log.debug("PUT /api/categories/{}", id);
        return service.update(request, id);
    }

    @Override
    public ResponseEntity<Void> delete(Long id) {
        log.debug("DELETE /api/categories/{}", id);
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

}
