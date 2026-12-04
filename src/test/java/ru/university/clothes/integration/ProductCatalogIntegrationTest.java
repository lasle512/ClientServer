package ru.university.clothes.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.SimpleKey;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import jakarta.servlet.http.Cookie;
import ru.university.clothes.dto.ProductRequest;
import ru.university.clothes.model.Category;
import ru.university.clothes.model.StockMovement;
import ru.university.clothes.model.StockMovementType;
import ru.university.clothes.model.StockReportType;
import ru.university.clothes.model.Store;
import ru.university.clothes.model.Supplier;
import ru.university.clothes.model.User;
import ru.university.clothes.repository.CategoryRepository;
import ru.university.clothes.repository.ProductRepository;
import ru.university.clothes.repository.StockMovementRepository;
import ru.university.clothes.repository.StoreRepository;
import ru.university.clothes.repository.SupplierRepository;
import ru.university.clothes.repository.UserRepository;
import ru.university.clothes.report.ReportStore;
import ru.university.clothes.service.ClothesService;
import ru.university.clothes.service.ProductCatalogCache;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
class ProductCatalogIntegrationTest {
    private static final String TEST_PASSWORD = "catalog-test-password";

    @TempDir
    private static Path storageRoot;

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.storage.root-dir", () -> storageRoot.toString());
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CategoryRepository categories;

    @Autowired
    private SupplierRepository suppliers;

    @Autowired
    private StoreRepository stores;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwords;

    @Autowired
    private StockMovementRepository movements;

    @Autowired
    private ProductRepository products;

    @Autowired
    private ReportStore reports;

    @Autowired
    private Clock clock;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private ClothesService clothesService;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private ObjectMapper json;

    private MockMvc mvc;
    private Category category;
    private Supplier supplier;
    private String prefix;
    private String employee;

    @BeforeEach
    void createReferences() {
        prefix = UUID.randomUUID().toString();
        employee = prefix + "-employee";
        users.save(User.builder().username(employee).password(passwords.encode(TEST_PASSWORD)).build());
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(get("/").with(user(employee)))
                .build();
        category = categories.save(Category.builder().name(prefix + " category").build());
        supplier = suppliers.save(Supplier.builder().name(prefix + " supplier").contactInfo("test").build());
    }

    @Test
    void filtersProductsAndPaginatesResults() throws Exception {
        long coat = createProduct("Coat", 3);
        createProduct("Boots", 0);
        createProduct("Scarf", 8);

        mvc.perform(get("/api/products")
                        .param("categoryId", category.getId().toString())
                        .param("supplierId", supplier.getId().toString())
                        .param("title", prefix.toUpperCase())
                        .param("lowStock", "true").param("stockQuantity", "3")
                        .param("page", "1").param("size", "1").param("sort", "title,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value((int) coat));

        mvc.perform(get("/api/products/{id}", coat))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(prefix + " Coat"));
    }

    @Test
    void cachesAvailabilityAndInvalidatesAfterCatalogEdits() throws Exception {
        long coat = createProduct("Coat", 3);
        expectAvailable(coat, "title", prefix + " Coat");
        Object cached = cache().get(SimpleKey.EMPTY).get();
        expectAvailable(coat, "title", prefix + " Coat");
        assertThat(cache().get(SimpleKey.EMPTY).get()).isSameAs(cached);

        long boots = createProduct("Boots", 2);
        assertThat(cache().get(SimpleKey.EMPTY)).isNull();
        expectAvailable(boots, "title", prefix + " Boots");

        mvc.perform(put("/api/products/{id}", coat)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(product("Updated coat"))))
                .andExpect(status().isOk());
        assertThat(cache().get(SimpleKey.EMPTY)).isNull();
        expectAvailable(coat, "title", prefix + " Updated coat");

        String categoryName = prefix + " renamed category";
        mvc.perform(put("/api/categories/{id}", category.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", categoryName))))
                .andExpect(status().isOk());
        expectAvailable(coat, "categoryName", categoryName);

        String supplierName = prefix + " renamed supplier";
        mvc.perform(put("/api/suppliers/{id}", supplier.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", supplierName, "contactInfo", "test"))))
                .andExpect(status().isOk());
        expectAvailable(coat, "supplierName", supplierName);

        mvc.perform(delete("/api/products/{id}", coat)).andExpect(status().isConflict());
        long empty = createProduct("Empty", 0);
        mvc.perform(delete("/api/products/{id}", empty)).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/{id}", empty)).andExpect(status().isNotFound());
    }

    @Test
    void persistsPhotoAndImportsSuccessfulCsvRows() throws Exception {
        long coat = createProduct("Coat", 1);
        expectAvailable(coat, "title", prefix + " Coat");
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a5ZUAAAAASUVORK5CYII=");
        String url = mvc.perform(multipart("/api/products/{id}/photo", coat)
                        .file(new MockMultipartFile("file", "coat.png", "image/png", png)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(url).startsWith("/product-photos/").endsWith(".png");
        assertThat(storageRoot.resolve(url.substring(1))).hasBinaryContent(png);
        mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(png));
        expectAvailable(coat, "photoUrl", url);
        mvc.perform(get("/api/products").param("photoUrl", url))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        String importedTitle = prefix + " Imported";
        String csv = """
                title,categoryName,supplierName,contactInfo,purchasePrice,minStockQuantity
                broken row
                %s,%s,%s,test,150.25,1
                """.formatted(importedTitle, category.getName(), supplier.getName());
        mvc.perform(multipart("/api/products/import")
                        .file(new MockMultipartFile("file", "products.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(1))
                .andExpect(jsonPath("$.failed").value(1));
        mvc.perform(get("/api/products").param("title", importedTitle))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].stockQuantity").value(0))
                .andExpect(jsonPath("$.content[0].purchasePrice").value(150.25));
    }

    @Test
    void keepsCachedProductsAfterRollbackAndEvictsAfterSale() throws Exception {
        long coat = createProduct("Coat", 1);
        long boots = createProduct("Boots", 0);
        long store = stores.save(Store.builder().address(prefix + " store").build()).getId();
        expectAvailable(coat, "stockQuantity", 1);
        Object cached = cache().get(SimpleKey.EMPTY).get();

        transactions.executeWithoutResult(transaction -> {
            clothesService.update(product("Uncommitted"), coat);
            assertThat(clothesService.findAvailable())
                    .anySatisfy(item -> {
                        assertThat(item.id()).isEqualTo(coat);
                        assertThat(item.title()).isEqualTo(prefix + " Uncommitted");
                    });
            transaction.setRollbackOnly();
        });
        assertThat(cache().get(SimpleKey.EMPTY).get()).isSameAs(cached);
        expectAvailable(coat, "title", prefix + " Coat");

        mvc.perform(post("/api/sales").contentType(MediaType.APPLICATION_JSON).content("""
                {"storeId":%d,"cashier":"test","items":[{"productId":%d,"quantity":1},{"productId":%d,"quantity":1}]}
                """.formatted(store, coat, boots)))
                .andExpect(status().isConflict());
        assertThat(cache().get(SimpleKey.EMPTY).get()).isSameAs(cached);
        expectAvailable(coat, "stockQuantity", 1);

        mvc.perform(post("/api/sales").contentType(MediaType.APPLICATION_JSON).content("""
                {"storeId":%d,"cashier":"test","items":[{"productId":%d,"quantity":1}]}
                """.formatted(store, coat)))
                .andExpect(status().isCreated());
        assertThat(cache().get(SimpleKey.EMPTY)).isNull();
        expectUnavailable(coat);
        mvc.perform(get("/api/stock-movements").param("productId", Long.toString(coat)).param("type", "ISSUE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].items[0].quantity").value(1));
    }

    @Test
    void recordsEmployeeAndRollsBackAnInvalidIssue() throws Exception {
        long product = createProduct("Adapter", 4);
        long empty = createProduct("Cable", 0);

        mvc.perform(post("/api/stock-movements").contentType(MediaType.APPLICATION_JSON).content("""
                {"type":"ISSUE","items":[{"productId":%d,"quantity":1},{"productId":%d,"quantity":1}]}
                """.formatted(product, empty))).andExpect(status().isConflict());
        expectAvailable(product, "stockQuantity", 4);

        mvc.perform(get("/api/stock-movements").param("productId", Long.toString(product)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("RECEIPT"))
                .andExpect(jsonPath("$.content[0].employee").value(prefix + "-employee"));

        mvc.perform(post("/api/stock-movements").contentType(MediaType.APPLICATION_JSON).content("""
                {"type":"ISSUE","items":[{"productId":%d,"quantity":0}]}
                """.formatted(product))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products/{id}", product))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastRestockedAt").value(LocalDate.now(clock).toString()));
    }

    @Test
    void reportUsesOpeningBalanceAndExportsSavedRows() throws Exception {
        long product = createProduct("Display & USB", 0);
        long noIssues = createProduct("Headphones", 0);
        long empty = createProduct("Out of stock", 0);
        LocalDate today = LocalDate.now(clock);
        historicalMovement(product, StockMovementType.RECEIPT, 10, today.minusDays(9));
        historicalMovement(product, StockMovementType.RECEIPT, 4, today.minusDays(5));
        historicalMovement(product, StockMovementType.ISSUE, 6, today.minusDays(2));
        historicalMovement(noIssues, StockMovementType.RECEIPT, 2, today.minusDays(1));

        String weekly = reports.request(StockReportType.STOCK_MOVEMENT, today.minusDays(7), today.minusDays(1),
                today.atStartOfDay(), null).reportId();
        assertThat(reports.generate(weekly)).isTrue();
        assertThat(reports.generate(weekly)).isFalse();
        var saved = reports.find(Long.parseLong(weekly)).orElseThrow().products().stream()
                .filter(row -> row.productId().equals(product)).findFirst().orElseThrow();
        assertThat(saved.openingStock()).isEqualTo(10);
        assertThat(saved.received()).isEqualTo(4);
        assertThat(saved.issued()).isEqualTo(6);
        assertThat(saved.stockQuantity()).isEqualTo(8);

        String inactive = reports.request(StockReportType.NO_ISSUES, today.minusDays(30), today.minusDays(1),
                today.atStartOfDay(), null).reportId();
        assertThat(reports.generate(inactive)).isTrue();
        assertThat(reports.find(Long.parseLong(inactive)).orElseThrow().products()).extracting("productId")
                .contains(noIssues).doesNotContain(product);

        String levels = reports.request(StockReportType.STOCK_LEVELS, today, today,
                LocalDateTime.now(clock).plusSeconds(1), null).reportId();
        assertThat(reports.generate(levels)).isTrue();
        mvc.perform(get("/api/reports/{id}", levels))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products[?(@.productId == %d)].stockStatus", noIssues).value("LOW"))
                .andExpect(jsonPath("$.products[?(@.productId == %d)].stockStatus", empty).value("OUT_OF_STOCK"));

        mvc.perform(get("/api/reports").param("type", "STOCK_MOVEMENT").param("from", today.minusDays(2).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reportId").value(weekly));
        mvc.perform(get("/api/reports/{id}", weekly))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        byte[] workbook = mvc.perform(get("/api/reports/{id}/export", weekly).param("format", "xlsx"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(workbook))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals("xl/worksheets/sheet1.xml")) {
                    assertThat(new String(zip.readAllBytes(), StandardCharsets.UTF_8))
                            .contains("Display &amp; USB", "Начальный остаток");
                    return;
                }
            }
        }
        throw new AssertionError("XLSX worksheet missing");
    }

    @Test
    void forecastsFromIssuesInCompletedDays() throws Exception {
        long product = createProduct("Monitor", 9);
        LocalDate today = LocalDate.now(clock);
        historicalMovement(product, StockMovementType.ISSUE, 3, today.minusDays(1));

        mvc.perform(get("/api/products/{id}/stock-forecast", product).param("days", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyIssueRate").value(1))
                .andExpect(jsonPath("$.estimatedStockoutDate").value(today.plusDays(6).toString()));
    }

    @Test
    void loggedInBrowserCanRequestAndDownloadAllThreeReportTypes() throws Exception {
        MockMvc browser = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        browser.perform(get("/api/reports")).andExpect(status().isUnauthorized());
        Cookie access = signIn(browser, TEST_PASSWORD).getCookie("access_token");
        assertThat(access).isNotNull();

        for (StockReportType type : StockReportType.values()) {
            String pending = browser.perform(post("/api/reports").param("type", type.name()).cookie(access))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.type").value(type.name()))
                    .andReturn().getResponse().getContentAsString();
            String id = json.readTree(pending).get("reportId").asText();

            await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> browser
                    .perform(get("/api/reports/{id}", id).cookie(access))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("COMPLETED")));
            browser.perform(get("/api/reports/{id}/export", id).param("format", "xlsx").cookie(access))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        }
    }

    @Test
    void refreshAndPasswordChangeUseAnActiveSession() throws Exception {
        MockMvc browser = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        browser.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", employee, "password", "incorrect"))))
                .andExpect(status().isUnauthorized());
        var session = signIn(browser, TEST_PASSWORD);
        Cookie refresh = session.getCookie("refresh_token");
        Cookie firstAccess = session.getCookie("access_token");
        Cookie renewed = browser.perform(post("/api/auth/refresh").cookie(refresh))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("access_token");
        assertThat(renewed.getValue()).isNotEqualTo(firstAccess.getValue());
        browser.perform(get("/api/auth/info").cookie(renewed)).andExpect(status().isOk());

        String newPassword = "new-catalog-password";
        browser.perform(put("/api/auth/change_password").cookie(renewed).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("currentPassword", TEST_PASSWORD,
                                "newPassword", newPassword, "confirmPassword", newPassword))))
                .andExpect(status().isOk());
        browser.perform(get("/api/auth/info").cookie(renewed)).andExpect(status().isUnauthorized());
        browser.perform(post("/api/auth/refresh").cookie(refresh)).andExpect(status().isUnauthorized());
        assertThat(signIn(browser, newPassword).getCookie("access_token")).isNotNull();
    }

    private MockHttpServletResponse signIn(MockMvc browser, String password) throws Exception {
        return browser.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", employee, "password", password))))
                .andExpect(status().isOk()).andReturn().getResponse();
    }

    private void historicalMovement(long productId, StockMovementType type, int quantity, LocalDate day) {
        transactions.executeWithoutResult(transaction -> {
            var product = products.findByIdForUpdate(productId).orElseThrow();
            LocalDateTime occurredAt = day.atTime(12, 0);
            if (product.getCreatedAt().isAfter(occurredAt)) {
                product.setCreatedAt(occurredAt);
            }
            product.setStockQuantity(product.getStockQuantity() + (type == StockMovementType.RECEIPT ? quantity : -quantity));
            StockMovement movement = new StockMovement(type, occurredAt, null);
            movement.addItem(product, quantity);
            movements.save(movement);
        });
    }

    private ProductRequest product(String title) {
        return new ProductRequest(prefix + " " + title, category.getId(), supplier.getId(), new BigDecimal("120.25"), 5);
    }

    private long createProduct(String title, int stock) throws Exception {
        String response = mvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(product(title))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(response).get("id").asLong();
        if (stock > 0) {
            mvc.perform(post("/api/stock-movements").contentType(MediaType.APPLICATION_JSON).content("""
                    {"type":"RECEIPT","items":[{"productId":%d,"quantity":%d}]}
                    """.formatted(id, stock))).andExpect(status().isCreated());
        }
        return id;
    }

    private void expectAvailable(long id, String field, Object value) throws Exception {
        mvc.perform(get("/api/products/available"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)].%s", id, field).value(value));
    }

    private void expectUnavailable(long id) throws Exception {
        mvc.perform(get("/api/products/available"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)]", id).isEmpty());
    }

    private Cache cache() {
        return cacheManager.getCache(ProductCatalogCache.NAME);
    }
}
