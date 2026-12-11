package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import ru.university.clothes.dto.SaleItemRequest;
import ru.university.clothes.dto.SaleItemResponse;
import ru.university.clothes.dto.SaleRequest;
import ru.university.clothes.dto.SaleResponse;
import ru.university.clothes.dto.StockMovementRequest;
import ru.university.clothes.model.Product;
import ru.university.clothes.model.Sale;
import ru.university.clothes.model.SaleItem;
import ru.university.clothes.model.StockMovement;
import ru.university.clothes.model.StockMovementType;
import ru.university.clothes.model.Store;
import ru.university.clothes.repository.SaleRepository;
import ru.university.clothes.repository.StoreRepository;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {
    private static final LocalDateTime SOLD_AT = LocalDateTime.of(2026, 11, 1, 10, 0);

    @Mock
    private SaleRepository repository;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private StockMovementService movements;

    @Captor
    private ArgumentCaptor<List<StockMovementRequest.Item>> movementItems;

    @InjectMocks
    private SaleService service;

    private static Store store(long id, String address) {
        Store store = mock(Store.class);
        lenient().when(store.getId()).thenReturn(id);
        lenient().when(store.getAddress()).thenReturn(address);
        return store;
    }

    private static Product product(long id, String title, String price) {
        return Product.builder().id(id).title(title).purchasePrice(new BigDecimal(price)).build();
    }

    private static Sale sale(Store store) {
        Sale sale = Sale.builder().store(store).soldAt(SOLD_AT).cashier("Ivan").build();
        sale.addItem(SaleItem.builder().product(product(10L, "Coat", "150.25")).quantity(2)
                .priceAtSaleTime(new BigDecimal("150.25")).build());
        sale.addItem(SaleItem.builder().product(product(11L, "Scarf", "10.00")).quantity(1)
                .priceAtSaleTime(new BigDecimal("10.00")).build());
        return sale;
    }

    @Test
    void searchMapsSalesAndPreservesPagination() {
        Pageable pageable = PageRequest.of(1, 2);
        Sale sale = sale(store(1L, "Tverskaya 1"));
        when(repository.findAll(ArgumentMatchers.<Specification<Sale>>any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(sale), pageable, 3));

        Page<SaleResponse> result = service.search(1L, SOLD_AT.minusDays(1), SOLD_AT, pageable);

        assertThat(result.getPageable()).isEqualTo(pageable);
        assertThat(result.getTotalElements()).isEqualTo(3);
        assertThat(result.getContent()).singleElement().satisfies(response -> {
            assertThat(response.storeId()).isEqualTo(1L);
            assertThat(response.storeAddress()).isEqualTo("Tverskaya 1");
            assertThat(response.soldAt()).isEqualTo(SOLD_AT);
            assertThat(response.cashier()).isEqualTo("Ivan");
            assertThat(response.total()).isEqualByComparingTo("310.50");
        });
    }

    @Test
    void findByIdBuildsItemsAndTotal() {

        Sale sale = sale(store(1L, "Tverskaya 1"));
        when(repository.findById(5L)).thenReturn(Optional.of(sale));

        SaleResponse response = service.findById(5L);

        assertThat(response.items()).extracting(SaleItemResponse::productId, SaleItemResponse::productTitle,
                        SaleItemResponse::quantity)
                .containsExactlyInAnyOrder(
                        org.assertj.core.api.Assertions.tuple(10L, "Coat", 2),
                        org.assertj.core.api.Assertions.tuple(11L, "Scarf", 1));
        assertThat(response.total()).isEqualByComparingTo("310.50"); // 150.25*2 + 10.00*1
    }

    @Test
    void findByIdReportsMissingSale() {
        when(repository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(5L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND")
                .hasMessageContaining("Sale not found");
    }

    @Test
    void createIssuesStockAndStoresSaleWithMovementTimeAndCurrentPrices() {
        Store store = store(1L, "Tverskaya 1");
        Product coat = product(10L, "Coat", "150.25");
        Product scarf = product(11L, "Scarf", "10.00");
        StockMovement movement = new StockMovement(StockMovementType.ISSUE, SOLD_AT, null);
        movement.addItem(coat, 2);
        movement.addItem(scarf, 1);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        when(movements.record(eq(StockMovementType.ISSUE), anyList(), eq("cashier1"))).thenReturn(movement);
        when(repository.save(any(Sale.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SaleResponse response = service.create(new SaleRequest(1L,
                List.of(new SaleItemRequest(10L, 2), new SaleItemRequest(11L, 1)), "Ivan"), "cashier1");

        verify(movements).record(eq(StockMovementType.ISSUE), movementItems.capture(), eq("cashier1"));
        assertThat(movementItems.getValue()).containsExactly(
                new StockMovementRequest.Item(10L, 2), new StockMovementRequest.Item(11L, 1));

        ArgumentCaptor<Sale> saved = ArgumentCaptor.forClass(Sale.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getStore()).isSameAs(store);
        assertThat(saved.getValue().getSoldAt()).isEqualTo(SOLD_AT);
        assertThat(saved.getValue().getCashier()).isEqualTo("Ivan");
        assertThat(saved.getValue().getItems()).extracting(SaleItem::getQuantity, SaleItem::getPriceAtSaleTime)
                .containsExactlyInAnyOrder(
                        org.assertj.core.api.Assertions.tuple(2, new BigDecimal("150.25")),
                        org.assertj.core.api.Assertions.tuple(1, new BigDecimal("10.00")));

        assertThat(response.storeId()).isEqualTo(1L);
        assertThat(response.storeAddress()).isEqualTo("Tverskaya 1");
        assertThat(response.cashier()).isEqualTo("Ivan");
        assertThat(response.soldAt()).isEqualTo(SOLD_AT);
        assertThat(response.total()).isEqualByComparingTo("310.50");
        assertThat(response.items()).hasSize(2);
    }

    @Test
    void createReportsMissingStoreBeforeTouchingStock() {
        when(storeRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(
                new SaleRequest(1L, List.of(new SaleItemRequest(10L, 1)), "Ivan"), "cashier1"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND")
                .hasMessageContaining("Store not found");

        verifyNoInteractions(movements);
        verify(repository, never()).save(any(Sale.class));
    }

    @Test
    void createDoesNotSaveSaleWhenStockIsInsufficient() {

        Store store = store(1L, "Tverskaya 1");
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        when(movements.record(eq(StockMovementType.ISSUE), anyList(), eq("cashier1")))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Not enough stock for product 10"));

        assertThatThrownBy(() -> service.create(
                new SaleRequest(1L, List.of(new SaleItemRequest(10L, 5)), "Ivan"), "cashier1"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409 CONFLICT")
                .hasMessageContaining("Not enough stock for product 10");

        verify(repository, never()).save(any(Sale.class));
    }
}
