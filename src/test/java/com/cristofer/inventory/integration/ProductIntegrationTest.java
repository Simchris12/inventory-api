package com.cristofer.inventory.integration;

import com.cristofer.inventory.dto.request.CategoryRequest;
import com.cristofer.inventory.dto.request.LoginRequest;
import com.cristofer.inventory.dto.request.ProductRequest;
import com.cristofer.inventory.dto.request.RegisterRequest;
import com.cristofer.inventory.dto.response.AuthResponse;
import com.cristofer.inventory.dto.response.CategoryResponse;
import com.cristofer.inventory.dto.response.ProductResponse;
import com.cristofer.inventory.model.User;
import com.cristofer.inventory.repository.CategoryRepository;
import com.cristofer.inventory.repository.ProductRepository;
import com.cristofer.inventory.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductIntegrationTest {

    private static final String PRODUCTS_URL = "/api/products";
    private static final String CATEGORIES_URL = "/categories";
    private static final String LOGIN_URL = "/api/v1/auth/login";
    private static final String REGISTER_URL = "/api/v1/auth/register";

    // Minimal valid PNG header bytes for multipart upload tests
    private static final byte[] SAMPLE_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    @Value("${app.admin.username}")
    private String adminUsername;

    @Value("${app.admin.password}")
    private String adminPassword;

    @Value("${file.upload-dir}")
    private String uploadDir;

    private String adminToken;
    private String userToken;
    private CategoryResponse defaultCategory;

    @BeforeEach
    void setUp() throws Exception {
        // Delete child records first to respect the foreign key constraint in PostgreSQL
        productRepository.deleteAll();
        categoryRepository.deleteAll();

        List<User> testUsers = userRepository.findAll().stream()
                .filter(user -> !adminUsername.equals(user.getUsername()))
                .toList();
        userRepository.deleteAll(testUsers);

        adminToken = loginAndGetToken(adminUsername, adminPassword);
        userToken = registerAndGetToken("productuser", "productuser@example.com", "UserPass123!");
        defaultCategory = createCategoryAsAdmin("Peripherals", "Keyboards, mice, and headsets");
    }

    @AfterEach
    void cleanUpUploadedFiles() throws IOException {
        Path uploadPath = Path.of(uploadDir);
        if (Files.exists(uploadPath)) {
            try (Stream<Path> files = Files.list(uploadPath)) {
                for (Path file : files.toList()) {
                    if (Files.isRegularFile(file)) {
                        Files.deleteIfExists(file);
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("GET /api/products without JWT should return 401 Unauthorized")
    void findAll_ShouldReturn401Unauthorized_WhenNoTokenProvided() throws Exception {
        mockMvc.perform(get(PRODUCTS_URL))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /api/products with ROLE_USER should return 403 Forbidden")
    void create_ShouldReturn403Forbidden_WhenAuthenticatedAsUser() throws Exception {
        ProductRequest request = buildProductRequest("Gaming Mouse", new BigDecimal("49.99"), 15, defaultCategory.getId());

        mockMvc.perform(post(PRODUCTS_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isString());

        assertThat(productRepository.count()).isZero();
    }

    @Test
    @DisplayName("GET /api/products with ROLE_USER should return paginated and filtered results")
    void findAll_ShouldReturnPaginatedAndFilteredProducts_WhenAuthenticatedAsUser() throws Exception {
        createProductAsAdmin("Mechanical Keyboard RGB", new BigDecimal("89.99"), 20, defaultCategory.getId());
        createProductAsAdmin("Wireless Mouse Pro", new BigDecimal("59.99"), 35, defaultCategory.getId());

        mockMvc.perform(get(PRODUCTS_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken))
                        .param("name", "keyboard")
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Mechanical Keyboard RGB"))
                .andExpect(jsonPath("$.content[0].category.id").value(defaultCategory.getId()))
                .andExpect(jsonPath("$.content[0].category.name").value("Peripherals"));
    }

    @Test
    @DisplayName("Full CRUD flow with ROLE_ADMIN should create, read, update, and delete product")
    void crudFlow_ShouldSucceed_WhenAuthenticatedAsAdmin() throws Exception {
        // 1. Create (201 Created)
        ProductResponse created = createProductAsAdmin("USB-C Hub", new BigDecimal("39.50"), 10, defaultCategory.getId());
        assertThat(created.getId()).isNotNull();
        assertThat(created.getCategory().getId()).isEqualTo(defaultCategory.getId());

        // 2. Get by ID as ROLE_USER (200 OK)
        mockMvc.perform(get(PRODUCTS_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.getId()))
                .andExpect(jsonPath("$.name").value("USB-C Hub"))
                .andExpect(jsonPath("$.stock").value(10));

        // 3. Update as ROLE_ADMIN (200 OK)
        ProductRequest updateRequest = buildProductRequest("USB-C Hub 7-in-1", new BigDecimal("45.00"), 25, defaultCategory.getId());
        mockMvc.perform(put(PRODUCTS_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("USB-C Hub 7-in-1"))
                .andExpect(jsonPath("$.price").value(45.00))
                .andExpect(jsonPath("$.stock").value(25));

        // 4. Delete as ROLE_ADMIN (204 No Content)
        mockMvc.perform(delete(PRODUCTS_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isNoContent());

        // 5. Verify removal (404 Not Found)
        mockMvc.perform(get(PRODUCTS_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST /api/products with duplicate name should return 409 Conflict")
    void create_ShouldReturn409Conflict_WhenProductNameAlreadyExists() throws Exception {
        createProductAsAdmin("Studio Microphone", new BigDecimal("129.99"), 8, defaultCategory.getId());

        ProductRequest duplicateRequest = buildProductRequest("Studio Microphone", new BigDecimal("139.99"), 5, defaultCategory.getId());

        mockMvc.perform(post(PRODUCTS_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateRequest)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    @DisplayName("POST /api/products with non-existent categoryId should return 404 Not Found")
    void create_ShouldReturn404NotFound_WhenCategoryDoesNotExist() throws Exception {
        ProductRequest request = buildProductRequest("Orphan Product", new BigDecimal("19.99"), 4, 99999L);

        mockMvc.perform(post(PRODUCTS_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    @DisplayName("POST /api/products with invalid fields should return 400 Bad Request")
    void create_ShouldReturn400BadRequest_WhenFieldsFailValidation() throws Exception {
        ProductRequest invalidRequest = buildProductRequest("AB", new BigDecimal("-10.00"), -5, null);

        mockMvc.perform(post(PRODUCTS_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").exists())
                .andExpect(jsonPath("$.price").exists())
                .andExpect(jsonPath("$.stock").exists())
                .andExpect(jsonPath("$.categoryId").exists());
    }

    @Test
    @DisplayName("POST /api/products/{id}/image with ROLE_USER should return 403 Forbidden")
    void uploadImage_ShouldReturn403Forbidden_WhenAuthenticatedAsUser() throws Exception {
        ProductResponse created = createProductAsAdmin("Webcam HD", new BigDecimal("69.99"), 12, defaultCategory.getId());

        MockMultipartFile imageFile = new MockMultipartFile(
                "file", "webcam.png", MediaType.IMAGE_PNG_VALUE, SAMPLE_PNG_BYTES
        );

        mockMvc.perform(multipart(PRODUCTS_URL + "/{id}/image", created.getId())
                        .file(imageFile)
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    @DisplayName("POST /api/products/{id}/image as ADMIN should store file and GET image should be publicly accessible")
    void uploadImageAndFetchPublicly_ShouldStoreFileAndServeWithoutJwt() throws Exception {
        ProductResponse created = createProductAsAdmin("Gaming Headset", new BigDecimal("99.99"), 18, defaultCategory.getId());

        MockMultipartFile imageFile = new MockMultipartFile(
                "file", "headset.png", MediaType.IMAGE_PNG_VALUE, SAMPLE_PNG_BYTES
        );

        MvcResult uploadResult = mockMvc.perform(multipart(PRODUCTS_URL + "/{id}/image", created.getId())
                        .file(imageFile)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl", startsWith("/api/products/images/")))
                .andReturn();

        ProductResponse updatedProduct = objectMapper.readValue(
                uploadResult.getResponse().getContentAsString(), ProductResponse.class
        );

        // Fetch the uploaded image WITHOUT any Authorization header (public route)
        mockMvc.perform(get(updatedProduct.getImageUrl()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(SAMPLE_PNG_BYTES));
    }

    @Test
    @DisplayName("POST /api/products/{id}/image with unsupported MIME type should return 400 Bad Request")
    void uploadImage_ShouldReturn400BadRequest_WhenFileTypeIsInvalid() throws Exception {
        ProductResponse created = createProductAsAdmin("Mouse Pad XL", new BigDecimal("24.99"), 40, defaultCategory.getId());

        MockMultipartFile invalidFile = new MockMultipartFile(
                "file", "notes.txt", MediaType.TEXT_PLAIN_VALUE, "not an image".getBytes()
        );

        mockMvc.perform(multipart(PRODUCTS_URL + "/{id}/image", created.getId())
                        .file(invalidFile)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isString());
    }

    // --- Helper methods ---

    private ProductRequest buildProductRequest(String name, BigDecimal price, Integer stock, Long categoryId) {
        ProductRequest request = new ProductRequest();
        request.setName(name);
        request.setPrice(price);
        request.setStock(stock);
        request.setCategoryId(categoryId);
        return request;
    }

    private CategoryResponse createCategoryAsAdmin(String name, String description) throws Exception {
        CategoryRequest request = new CategoryRequest(name, description);

        MvcResult result = mockMvc.perform(post(CATEGORIES_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), CategoryResponse.class);
    }

    private ProductResponse createProductAsAdmin(String name, BigDecimal price, Integer stock, Long categoryId) throws Exception {
        ProductRequest request = buildProductRequest(name, price, stock, categoryId);

        MvcResult result = mockMvc.perform(post(PRODUCTS_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), ProductResponse.class);
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        LoginRequest request = LoginRequest.builder()
                .username(username)
                .password(password)
                .build();

        MvcResult result = mockMvc.perform(post(LOGIN_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class).getToken();
    }

    private String registerAndGetToken(String username, String email, String password) throws Exception {
        RegisterRequest request = RegisterRequest.builder()
                .username(username)
                .email(email)
                .password(password)
                .build();

        MvcResult result = mockMvc.perform(post(REGISTER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), AuthResponse.class).getToken();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}