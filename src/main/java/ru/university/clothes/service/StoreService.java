package ru.university.clothes.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.StoreRequest;
import ru.university.clothes.dto.StoreResponse;
import ru.university.clothes.model.Store;
import ru.university.clothes.repository.StoreRepository;

@Service 
@RequiredArgsConstructor 
@Slf4j
public class StoreService {

    private final StoreRepository repository;

    public List<StoreResponse> findAll() {
        log.debug("Fetching all stores");
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    public StoreResponse findById(Long id) {
        log.debug("Fetching store: id={}", id);
        return toResponse(getEntity(id));
    }

    public StoreResponse create(StoreRequest request) {
        Store store = Store.builder().address(request.address()).build();
        Store saved = repository.save(store);
        log.info("Store created: id={}", saved.getId());
        return toResponse(saved);
    }

    public StoreResponse update(StoreRequest request, Long id) {
        Store store = getEntity(id);
        store.setAddress(request.address());
        Store saved = repository.save(store);
        log.info("Store updated: id={}", saved.getId());
        return toResponse(saved);
    }

    public void delete(Long id) {
        log.info("Deleting store: id={}", id);
        repository.delete(getEntity(id));
    }

    private Store getEntity(Long id) {
        return repository.findById(id).orElseThrow(
            () -> {
                log.warn("Store not found: id={}", id);
                return new ResponseStatusException(HttpStatus.NOT_FOUND, "Store not found");
            });
    }

    private StoreResponse toResponse(Store store) {
        return new StoreResponse(store.getId(), store.getAddress());
    }

}