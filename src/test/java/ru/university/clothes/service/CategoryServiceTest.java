package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import ru.university.clothes.dto.CategoryRequest;
import ru.university.clothes.dto.CategoryResponse;
import ru.university.clothes.model.Category;
import ru.university.clothes.repository.CategoryRepository;

/** Логика сервиса без Spring. Аннотации @Cacheable/@CacheEvict проверяются в CategoryServiceCachingTest. */
@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {
    @Mock
    private CategoryRepository repository;

    @Mock
    private ProductCatalogCache productCatalogCache;

    @InjectMocks
    private CategoryService service;

    private static Category category(long id, String name) {
        return Category.builder().id(id).name(name).build();
    }

    private static void assertNotFound(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND")
                .hasMessageContaining("Category not found");
    }

    @Test
    void findAllMapsEveryCategory() {
        when(repository.findAll()).thenReturn(List.of(category(1L, "Coats"), category(2L, "Boots")));

        assertThat(service.findAll()).containsExactly(new CategoryResponse(1L, "Coats"), new CategoryResponse(2L, "Boots"));
    }

    @Test
    void findByIdReturnsCategory() {
        when(repository.findById(1L)).thenReturn(Optional.of(category(1L, "Coats")));

        assertThat(service.findById(1L)).isEqualTo(new CategoryResponse(1L, "Coats"));
    }

    @Test
    void findByIdReportsMissingCategory() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.findById(1L));
    }

    @Test
    void createSavesCategoryWithRequestedName() {
        when(repository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CategoryResponse created = service.create(new CategoryRequest("Coats"));

        ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Coats");
        assertThat(created.name()).isEqualTo("Coats");
    }

    @Test
    void updateRenamesSavesAndInvalidatesCatalogCache() {
        Category existing = category(1L, "Old");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        CategoryResponse updated = service.update(new CategoryRequest("New"), 1L);

        assertThat(existing.getName()).isEqualTo("New");
        assertThat(updated).isEqualTo(new CategoryResponse(1L, "New"));
        InOrder order = inOrder(repository, productCatalogCache);
        order.verify(repository).save(existing);
        order.verify(productCatalogCache).invalidate();
    }

    @Test
    void updateReportsMissingCategoryWithoutSideEffects() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.update(new CategoryRequest("New"), 1L));
        verify(repository, never()).save(any(Category.class));
        verifyNoInteractions(productCatalogCache);
    }

    @Test
    void deleteRemovesExistingCategory() {
        Category existing = category(1L, "Coats");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        service.delete(1L);

        verify(repository).delete(existing);
    }

    @Test
    void deleteReportsMissingCategoryWithoutDeleting() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.delete(1L));
        verify(repository, never()).delete(any(Category.class));
    }
}
