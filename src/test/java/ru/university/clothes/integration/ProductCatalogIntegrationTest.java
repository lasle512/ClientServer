package ru.university.clothes.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import ru.university.clothes.dto.ProductRequest;
import ru.university.clothes.model.Category;
import ru.university.clothes.model.Store;
import ru.university.clothes.model.Supplier;
import ru.university.clothes.repository.CategoryRepository;
import ru.university.clothes.repository.StoreRepository;
import ru.university.clothes.repository.SupplierRepository;
import ru.university.clothes.service.ClothesService;
import ru.university.clothes.service.ProductCatalogCache;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
class ProductCatalogIntegrationTest {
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

    @BeforeEach
    void createReferences() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .defaultRequest(get("/").with(user("catalog-test")))
                .build();
        prefix = UUID.randomUUID().toString();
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
                        .content(json.writeValueAsString(product("Updated coat", 3))))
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

        mvc.perform(delete("/api/products/{id}", coat)).andExpect(status().isNoContent());
        expectUnavailable(coat);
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
        expectAvailable(coat, "photoUrl", url);
        mvc.perform(get("/api/products").param("photoUrl", url))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        String importedTitle = prefix + " Imported";
        String csv = """
                title,categoryName,supplierName,contact_info,Price,stockQuantity,lastRestockedAt
                broken row
                %s,%s,%s,test,150,1,2026-11-01
                """.formatted(importedTitle, category.getName(), supplier.getName());
        mvc.perform(multipart("/api/products/import")
                        .file(new MockMultipartFile("file", "products.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(1))
                .andExpect(jsonPath("$.failed").value(1));
        mvc.perform(get("/api/products/available"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.title == '%s')].stockQuantity", importedTitle).value(1));
    }

    @Test
    void keepsCachedProductsAfterRollbackAndEvictsAfterSale() throws Exception {
        long coat = createProduct("Coat", 1);
        long boots = createProduct("Boots", 0);
        long store = stores.save(Store.builder().address(prefix + " store").build()).getId();
        expectAvailable(coat, "stockQuantity", 1);
        Object cached = cache().get(SimpleKey.EMPTY).get();

        transactions.executeWithoutResult(transaction -> {
            clothesService.update(product("Uncommitted", 1), coat);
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
    }

    private ProductRequest product(String title, int stock) {
        return new ProductRequest(prefix + " " + title, category.getId(), supplier.getId(), 120, stock,
                LocalDate.of(2026, 11, 1));
    }

    private long createProduct(String title, int stock) throws Exception {
        String response = mvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(product(title, stock))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("id").asLong();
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
