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

import ru.university.clothes.dto.SupplierRequest;
import ru.university.clothes.dto.SupplierResponse;
import ru.university.clothes.model.Supplier;
import ru.university.clothes.repository.SupplierRepository;

@ExtendWith(MockitoExtension.class)
class SupplierServiceTest {
    @Mock
    private SupplierRepository repository;

    @Mock
    private ProductCatalogCache productCatalogCache;

    @InjectMocks
    private SupplierService service;

    private static Supplier supplier(long id, String name, String contact) {
        return Supplier.builder().id(id).name(name).contactInfo(contact).build();
    }

    private static void assertNotFound(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND")
                .hasMessageContaining("Supplier not found");
    }

    @Test
    void findAllMapsEverySupplier() {
        when(repository.findAll()).thenReturn(List.of(supplier(1L, "Acme", "a@x.com"), supplier(2L, "Globex", "g@x.com")));

        assertThat(service.findAll()).containsExactly(
                new SupplierResponse(1L, "Acme", "a@x.com"), new SupplierResponse(2L, "Globex", "g@x.com"));
    }

    @Test
    void findByIdReturnsSupplier() {
        when(repository.findById(1L)).thenReturn(Optional.of(supplier(1L, "Acme", "a@x.com")));

        assertThat(service.findById(1L)).isEqualTo(new SupplierResponse(1L, "Acme", "a@x.com"));
    }

    @Test
    void findByIdReportsMissingSupplier() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.findById(1L));
    }

    @Test
    void createSavesSupplierWithNameAndContact() {
        when(repository.save(any(Supplier.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SupplierResponse created = service.create(new SupplierRequest("Acme", "a@x.com"));

        ArgumentCaptor<Supplier> saved = ArgumentCaptor.forClass(Supplier.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Acme");
        assertThat(saved.getValue().getContactInfo()).isEqualTo("a@x.com");
        assertThat(created.name()).isEqualTo("Acme");
        assertThat(created.contactInfo()).isEqualTo("a@x.com");
    }

    @Test
    void updateChangesFieldsSavesAndInvalidatesCatalogCache() {
        Supplier existing = supplier(1L, "Old", "old@x.com");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        SupplierResponse updated = service.update(new SupplierRequest("New", "new@x.com"), 1L);

        assertThat(existing.getName()).isEqualTo("New");
        assertThat(existing.getContactInfo()).isEqualTo("new@x.com");
        assertThat(updated).isEqualTo(new SupplierResponse(1L, "New", "new@x.com"));
        // кэш каталога содержит имя поставщика, поэтому сбрасывается после сохранения
        InOrder order = inOrder(repository, productCatalogCache);
        order.verify(repository).save(existing);
        order.verify(productCatalogCache).invalidate();
    }

    @Test
    void updateReportsMissingSupplierWithoutSideEffects() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.update(new SupplierRequest("New", "new@x.com"), 1L));
        verify(repository, never()).save(any(Supplier.class));
        verifyNoInteractions(productCatalogCache);
    }

    @Test
    void deleteRemovesExistingSupplier() {
        Supplier existing = supplier(1L, "Acme", "a@x.com");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        service.delete(1L);

        verify(repository).delete(existing);
    }

    @Test
    void deleteReportsMissingSupplierWithoutDeleting() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.delete(1L));
        verify(repository, never()).delete(any(Supplier.class));
    }
}
