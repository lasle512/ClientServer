package ru.university.clothes.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.SupplierRequest;
import ru.university.clothes.dto.SupplierResponse;
import ru.university.clothes.model.Supplier;
import ru.university.clothes.repository.SupplierRepository;

@Service 
@RequiredArgsConstructor 
@Slf4j
public class SupplierService {

    private final SupplierRepository repository;
    private final ProductCatalogCache productCatalogCache;

    public List<SupplierResponse> findAll() {
        log.debug("Fetching all suppliers");
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    public SupplierResponse findById(Long id) {
        log.debug("Fetching supplier: id={}", id);
        return toResponse(getEntity(id));
    }

    public SupplierResponse create(SupplierRequest request) {
        Supplier supplier = Supplier.builder()
            .name(request.name())
            .contactInfo(request.contactInfo())
            .build();
        Supplier saved = repository.save(supplier);
        log.info("Supplier created: id={}, name={}", saved.getId(), saved.getName());
        return toResponse(saved);
    }

    public SupplierResponse update(SupplierRequest request, Long id) {
        Supplier supplier = getEntity(id);
        supplier.setName(request.name());
        supplier.setContactInfo(request.contactInfo());
        Supplier saved = repository.save(supplier);
        log.info("Supplier updated: id={}, name={}", saved.getId(), saved.getName());
        productCatalogCache.invalidate();
        return toResponse(saved);
    }

    public void delete(Long id) {
        log.info("Deleting supplier: id={}", id);
        repository.delete(getEntity(id));
    }

    private Supplier getEntity(Long id) {
        return repository.findById(id).orElseThrow(
            () -> {
                log.warn("Supplier not found: id={}", id);
                return new ResponseStatusException(HttpStatus.NOT_FOUND, "Supplier not found");
            });
    }

    private SupplierResponse toResponse(Supplier supplier) {
        return new SupplierResponse(supplier.getId(), supplier.getName(), supplier.getContactInfo());
    }

}
