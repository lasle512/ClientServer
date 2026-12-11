package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import ru.university.clothes.dto.StoreRequest;
import ru.university.clothes.dto.StoreResponse;
import ru.university.clothes.model.Store;
import ru.university.clothes.repository.StoreRepository;

@ExtendWith(MockitoExtension.class)
class StoreServiceTest {
    @Mock
    private StoreRepository repository;

    @InjectMocks
    private StoreService service;

    private static Store storeWithId(long id, String address) {
        Store store = mock(Store.class);
        lenient().when(store.getId()).thenReturn(id);
        lenient().when(store.getAddress()).thenReturn(address);
        return store;
    }

    private static void assertNotFound(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND")
                .hasMessageContaining("Store not found");
    }

    @Test
    void findAllMapsEveryStore() {
        Store first = storeWithId(1L, "Tverskaya 1");
        Store second = storeWithId(2L, "Arbat 10");
        when(repository.findAll()).thenReturn(List.of(first, second));

        assertThat(service.findAll()).containsExactly(
                new StoreResponse(1L, "Tverskaya 1"),
                new StoreResponse(2L, "Arbat 10"));
    }

    @Test
    void findByIdReturnsStore() {
        Store store = storeWithId(2L, "Arbat 10");
        when(repository.findById(2L)).thenReturn(Optional.of(store));

        assertThat(service.findById(2L)).isEqualTo(new StoreResponse(2L, "Arbat 10"));
    }

    @Test
    void findByIdReportsMissingStore() {
        when(repository.findById(2L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.findById(2L));
    }

    @Test
    void createSavesStoreWithRequestedAddress() {
        when(repository.save(any(Store.class))).thenAnswer(invocation -> invocation.getArgument(0));

        StoreResponse created = service.create(new StoreRequest("Arbat 10"));

        ArgumentCaptor<Store> saved = ArgumentCaptor.forClass(Store.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getAddress()).isEqualTo("Arbat 10");
        assertThat(created.address()).isEqualTo("Arbat 10");
    }

    @Test
    void updateChangesAddressOfExistingStore() {
        Store existing = Store.builder().address("Old").build();
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        StoreResponse updated = service.update(new StoreRequest("New"), 1L);

        assertThat(existing.getAddress()).isEqualTo("New");
        assertThat(updated.address()).isEqualTo("New");
        verify(repository).save(existing);
    }

    @Test
    void updateReportsMissingStoreWithoutSaving() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.update(new StoreRequest("New"), 1L));
        verify(repository, never()).save(any(Store.class));
    }

    @Test
    void deleteRemovesExistingStore() {
        Store existing = storeWithId(1L, "Arbat 10");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        service.delete(1L);

        verify(repository).delete(existing);
    }

    @Test
    void deleteReportsMissingStoreWithoutDeleting() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.delete(1L));
        verify(repository, never()).delete(any(Store.class));
    }
}
