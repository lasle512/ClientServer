package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import ru.university.clothes.dto.StockMovementRequest;
import ru.university.clothes.dto.StockMovementResponse;
import ru.university.clothes.model.Product;
import ru.university.clothes.model.StockMovement;
import ru.university.clothes.model.StockMovementType;
import ru.university.clothes.model.User;
import ru.university.clothes.repository.ProductRepository;
import ru.university.clothes.repository.StockLedgerLock;
import ru.university.clothes.repository.StockMovementRepository;
import ru.university.clothes.repository.UserRepository;
import ru.university.clothes.service.StockMovementService.LowStock;

@ExtendWith(MockitoExtension.class)
class StockMovementServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 1, 10, 0);
    private static final Pageable PAGE = PageRequest.of(0, 10);

    @Mock
    private ProductRepository products;

    @Mock
    private UserRepository users;

    @Mock
    private StockMovementRepository movements;

    @Mock
    private ProductCatalogCache cache;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private StockLedgerLock ledgerLock;

    @Spy
    private Clock clock = Clock.fixed(Instant.parse("2026-11-01T10:00:00Z"), ZoneOffset.UTC);

    @Captor
    private ArgumentCaptor<Specification<StockMovement>> specification;

    @InjectMocks
    private StockMovementService service;

    private User employee;

    @BeforeEach
    void setUp() {
        employee = mock(User.class);
        lenient().when(employee.getId()).thenReturn(5L);
        lenient().when(employee.getUsername()).thenReturn("emp");
        lenient().when(users.findByUsername("emp")).thenReturn(Optional.of(employee));
        lenient().when(movements.save(any(StockMovement.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static Product product(long id, String title, int stock, int minimum) {
        return Product.builder().id(id).title(title).stockQuantity(stock).minStockQuantity(minimum).build();
    }

    private Product lockable(Product product) {
        when(products.findByIdForUpdate(product.getId())).thenReturn(Optional.of(product));
        return product;
    }

    private static StockMovementRequest.Item item(long productId, int quantity) {
        return new StockMovementRequest.Item(productId, quantity);
    }

    private static void assertStatus(ThrowingCallable call, HttpStatus status, String reason) {
        assertThatThrownBy(call)
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining(status.value() + " " + status.name())
                .hasMessageContaining(reason);
    }

    // ---- record ----

    @Test
    void receiptIncreasesStockStampsRestockDateAndInvalidatesCache() {
        Product coat = lockable(product(1L, "Coat", 4, 3));

        StockMovement movement = service.record(StockMovementType.RECEIPT, List.of(item(1L, 6)), "emp");

        assertThat(coat.getStockQuantity()).isEqualTo(10);
        assertThat(coat.getLastRestockedAt()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(movement.getType()).isEqualTo(StockMovementType.RECEIPT);
        assertThat(movement.getOccurredAt()).isEqualTo(NOW);
        assertThat(movement.getItems()).singleElement().satisfies(line -> {
            assertThat(line.getProduct()).isSameAs(coat);
            assertThat(line.getQuantity()).isEqualTo(6);
        });
        InOrder order = inOrder(movements, cache);
        order.verify(movements).save(movement);
        order.verify(cache).invalidate();
        verifyNoInteractions(events);
    }

    @Test
    void issueReducesStockAndKeepsRestockDate() {
        Product coat = lockable(product(1L, "Coat", 10, 3));

        service.record(StockMovementType.ISSUE, List.of(item(1L, 4)), "emp");

        assertThat(coat.getStockQuantity()).isEqualTo(6);
        assertThat(coat.getLastRestockedAt()).isNull();
        verify(cache).invalidate();
        verifyNoInteractions(events);
    }

    @Test
    void issuePublishesLowStockWhenCrossingMinimum() {
        lockable(product(1L, "Coat", 5, 3));

        service.record(StockMovementType.ISSUE, List.of(item(1L, 3)), "emp");

        verify(events).publishEvent(new LowStock(1L, "Coat", 2, 3));
    }

    @Test
    void issuePublishesLowStockWhenStockRunsOut() {
        lockable(product(1L, "Coat", 3, 3));

        service.record(StockMovementType.ISSUE, List.of(item(1L, 3)), "emp");

        verify(events).publishEvent(new LowStock(1L, "Coat", 0, 3));
    }

    @Test
    void issueDoesNotPublishLowStockWhenStockEqualsMinimum() {
        lockable(product(1L, "Coat", 5, 3));

        service.record(StockMovementType.ISSUE, List.of(item(1L, 2)), "emp");

        verifyNoInteractions(events);
    }

    @Test
    void issueDoesNotRepeatLowStockWhenAlreadyBelowMinimum() {
        lockable(product(1L, "Coat", 2, 3));

        service.record(StockMovementType.ISSUE, List.of(item(1L, 1)), "emp");

        verifyNoInteractions(events);
    }

    @Test
    void receiptNeverPublishesLowStock() {
        lockable(product(1L, "Coat", 1, 3));

        service.record(StockMovementType.RECEIPT, List.of(item(1L, 1)), "emp");

        verifyNoInteractions(events);
    }

    @Test
    void issueBeyondStockIsRejectedWithoutChangesOrSideEffects() {
        Product coat = lockable(product(1L, "Coat", 2, 1));

        assertStatus(() -> service.record(StockMovementType.ISSUE, List.of(item(1L, 3)), "emp"),
                HttpStatus.CONFLICT, "Not enough stock for product 1");

        assertThat(coat.getStockQuantity()).isEqualTo(2);
        verify(movements, never()).save(any(StockMovement.class));
        verifyNoInteractions(cache, events);
    }

    @Test
    void receiptBeyondIntegerLimitIsRejected() {
        Product coat = lockable(product(1L, "Coat", Integer.MAX_VALUE, 1));

        assertStatus(() -> service.record(StockMovementType.RECEIPT, List.of(item(1L, 1)), "emp"),
                HttpStatus.CONFLICT, "Stock limit exceeded for product 1");

        assertThat(coat.getStockQuantity()).isEqualTo(Integer.MAX_VALUE);
        verify(movements, never()).save(any(StockMovement.class));
    }

    @Test
    void duplicateProductLinesAreMergedIntoOne() {
        Product coat = lockable(product(1L, "Coat", 10, 1));

        StockMovement movement = service.record(StockMovementType.ISSUE, List.of(item(1L, 2), item(1L, 3)), "emp");

        verify(products, times(1)).findByIdForUpdate(1L);
        assertThat(coat.getStockQuantity()).isEqualTo(5);
        assertThat(movement.getItems()).singleElement().satisfies(line -> assertThat(line.getQuantity()).isEqualTo(5));
    }

    @Test
    void mergedDuplicatesAreCheckedAgainstStockAsOneIssue() {
        lockable(product(1L, "Coat", 4, 1));

        assertStatus(() -> service.record(StockMovementType.ISSUE, List.of(item(1L, 2), item(1L, 3)), "emp"),
                HttpStatus.CONFLICT, "Not enough stock for product 1");
    }

    @Test
    void locksLedgerFirstAndThenProductsInAscendingIdOrder() {
        lockable(product(1L, "A", 10, 0));
        lockable(product(2L, "B", 10, 0));
        lockable(product(3L, "C", 10, 0));

        service.record(StockMovementType.ISSUE, List.of(item(3L, 1), item(1L, 1), item(2L, 1)), "emp");

        InOrder order = inOrder(ledgerLock, products);
        order.verify(ledgerLock).writing();
        order.verify(products).findByIdForUpdate(1L);
        order.verify(products).findByIdForUpdate(2L);
        order.verify(products).findByIdForUpdate(3L);
    }

    @Test
    void unknownEmployeeIsForbiddenBeforeAnyLocking() {
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());

        assertStatus(() -> service.record(StockMovementType.ISSUE, List.of(item(1L, 1)), "ghost"),
                HttpStatus.FORBIDDEN, "Employee account not found");

        verifyNoInteractions(ledgerLock, products, cache, events);
    }

    @Test
    void unknownProductIsReportedAsNotFound() {
        when(products.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertStatus(() -> service.record(StockMovementType.ISSUE, List.of(item(99L, 1)), "emp"),
                HttpStatus.NOT_FOUND, "Product not found: 99");

        verify(movements, never()).save(any(StockMovement.class));
        verifyNoInteractions(cache);
    }

    // ---- create ----

    @Test
    void createReturnsMovementWithEmployeeAndItems() {
        lockable(product(1L, "Coat", 10, 1));

        StockMovementResponse response = service.create(
                new StockMovementRequest(StockMovementType.ISSUE, List.of(item(1L, 3))), "emp");

        assertThat(response).isEqualTo(new StockMovementResponse(null, StockMovementType.ISSUE, NOW, 5L, "emp",
                List.of(new StockMovementResponse.Item(1L, "Coat", 3))));
    }

    // ---- history ----

    @Test
    void historyMapsMovementsAndPreservesPagination() {
        Pageable page = PageRequest.of(0, 1);
        StockMovement movement = new StockMovement(StockMovementType.RECEIPT, NOW, employee);
        movement.addItem(product(1L, "Coat", 0, 0), 5);
        when(movements.findAll(ArgumentMatchers.<Specification<StockMovement>>any(), eq(page)))
                .thenReturn(new PageImpl<>(List.of(movement), page, 7));

        Page<StockMovementResponse> result = service.history(1L, null, null, null, page);

        assertThat(result.getTotalElements()).isEqualTo(7);
        assertThat(result.getContent()).containsExactly(new StockMovementResponse(null, StockMovementType.RECEIPT,
                NOW, 5L, "emp", List.of(new StockMovementResponse.Item(1L, "Coat", 5))));
    }

    @Test
    void historyMapsMovementWithoutEmployeeToNulls() {
        StockMovement movement = new StockMovement(StockMovementType.ISSUE, NOW, null);
        movement.addItem(product(1L, "Coat", 0, 0), 2);
        when(movements.findAll(ArgumentMatchers.<Specification<StockMovement>>any(), eq(PAGE)))
                .thenReturn(new PageImpl<>(List.of(movement), PAGE, 1));

        assertThat(service.history(null, null, null, null, PAGE).getContent()).singleElement().satisfies(response -> {
            assertThat(response.employeeId()).isNull();
            assertThat(response.employee()).isNull();
        });
    }

    @Test
    void historyRejectsPeriodWhereFromIsNotBeforeTo() {
        assertStatus(() -> service.history(null, null, NOW, NOW, PAGE), HttpStatus.BAD_REQUEST, "from must be before to");
        assertStatus(() -> service.history(null, null, NOW, NOW.minusDays(1), PAGE),
                HttpStatus.BAD_REQUEST, "from must be before to");

        verifyNoInteractions(movements);
    }

    @Test
    void historyAcceptsOpenEndedPeriods() {
        when(movements.findAll(ArgumentMatchers.<Specification<StockMovement>>any(), eq(PAGE)))
                .thenReturn(Page.empty(PAGE));

        assertThatCode(() -> {
            service.history(null, null, NOW, null, PAGE);
            service.history(null, null, null, NOW, PAGE);
        }).doesNotThrowAnyException();
    }

    @SuppressWarnings("unchecked")
    @Test
    void historyWithoutFiltersAddsNoConditions() {
        when(movements.findAll(ArgumentMatchers.<Specification<StockMovement>>any(), eq(PAGE)))
                .thenReturn(Page.empty(PAGE));
        service.history(null, null, null, null, PAGE);
        verify(movements).findAll(specification.capture(), eq(PAGE));

        CriteriaBuilder cb = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        Root<StockMovement> root = mock(Root.class, RETURNS_DEEP_STUBS);
        CriteriaQuery<?> query = mock(CriteriaQuery.class, RETURNS_DEEP_STUBS);
        specification.getValue().toPredicate(root, query, cb);

        verify(cb).conjunction();
        verifyNoInteractions(root, query);
    }

    @SuppressWarnings("unchecked")
    @Test
    void historyWithAllFiltersUsesTypePeriodAndProductSubquery() {
        when(movements.findAll(ArgumentMatchers.<Specification<StockMovement>>any(), eq(PAGE)))
                .thenReturn(Page.empty(PAGE));
        service.history(5L, StockMovementType.ISSUE, NOW.minusDays(1), NOW, PAGE);
        verify(movements).findAll(specification.capture(), eq(PAGE));

        CriteriaBuilder cb = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        Root<StockMovement> root = mock(Root.class, RETURNS_DEEP_STUBS);
        CriteriaQuery<?> query = mock(CriteriaQuery.class, RETURNS_DEEP_STUBS);
        specification.getValue().toPredicate(root, query, cb);

        verify(root).get("type");
        verify(root, times(2)).get("occurredAt");
        verify(cb).equal(ArgumentMatchers.<Expression<?>>any(), eq(StockMovementType.ISSUE));
        verify(query).subquery(Long.class);
    }

    @SuppressWarnings("unchecked")
    @Test
    void historyWithoutProductDoesNotBuildSubquery() {
        when(movements.findAll(ArgumentMatchers.<Specification<StockMovement>>any(), eq(PAGE)))
                .thenReturn(Page.empty(PAGE));
        service.history(null, StockMovementType.RECEIPT, null, null, PAGE);
        verify(movements).findAll(specification.capture(), eq(PAGE));

        CriteriaBuilder cb = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        Root<StockMovement> root = mock(Root.class, RETURNS_DEEP_STUBS);
        CriteriaQuery<?> query = mock(CriteriaQuery.class, RETURNS_DEEP_STUBS);
        specification.getValue().toPredicate(root, query, cb);

        verify(root).get("type");
        verify(query, never()).subquery(Long.class);
    }

    // ---- listener ----

    @Test
    void lowStockListenerOnlyLogs() {
        assertThatCode(() -> service.onLowStock(new LowStock(1L, "Coat", 1, 3))).doesNotThrowAnyException();
        verifyNoInteractions(cache, events);
    }
}
