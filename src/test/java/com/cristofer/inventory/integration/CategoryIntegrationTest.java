package com.cristofer.inventory.integration;

import com.cristofer.inventory.dto.request.CategoryRequest;
import com.cristofer.inventory.dto.request.LoginRequest;
import com.cristofer.inventory.dto.request.RegisterRequest;
import com.cristofer.inventory.dto.response.AuthResponse;
import com.cristofer.inventory.dto.response.CategoryResponse;
import com.cristofer.inventory.model.User;
import com.cristofer.inventory.repository.CategoryRepository;
import com.cristofer.inventory.repository.ProductRepository;
import com.cristofer.inventory.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CategoryIntegrationTest {

    private static final String CATEGORIES_URL = "/categories";
    private static final String LOGIN_URL = "/api/v1/auth/login";
    private static final String REGISTER_URL = "/api/v1/auth/register";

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

    private String adminToken;
    private String userToken;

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
        userToken = registerAndGetToken("regularuser", "regularuser@example.com", "UserPass123!");
    }

    @Test
    @DisplayName("GET /categories without JWT should return 401 Unauthorized")
    void findAll_ShouldReturn401Unauthorized_WhenNoTokenProvided() throws Exception {
        mockMvc.perform(get(CATEGORIES_URL))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /categories with ROLE_USER should return 403 Forbidden")
    void create_ShouldReturn403Forbidden_WhenAuthenticatedAsUser() throws Exception {
        CategoryRequest request = new CategoryRequest("Peripherals", "Keyboards and mice");

        mockMvc.perform(post(CATEGORIES_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isString());

        assertThat(categoryRepository.count()).isZero();
    }

    @Test
    @DisplayName("GET /categories and GET /categories/{id} with ROLE_USER should return 200 OK")
    void readEndpoints_ShouldReturn200Ok_WhenAuthenticatedAsUser() throws Exception {
        CategoryResponse created = createCategoryAsAdmin("Monitors", "Gaming and office displays");

        mockMvc.perform(get(CATEGORIES_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Monitors"));

        mockMvc.perform(get(CATEGORIES_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.getId()))
                .andExpect(jsonPath("$.name").value("Monitors"));
    }

    @Test
    @DisplayName("Full CRUD flow with ROLE_ADMIN should persist, update, and delete category")
    void crudFlow_ShouldSucceed_WhenAuthenticatedAsAdmin() throws Exception {
        // 1. Create (201 Created)
        CategoryResponse created = createCategoryAsAdmin("Storage", "SSDs and NVMe drives");
        assertThat(created.getId()).isNotNull();

        // 2. Update (200 OK)
        CategoryRequest updateRequest = new CategoryRequest("Storage & Memory", "SSDs, NVMe, and RAM");
        mockMvc.perform(put(CATEGORIES_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Storage & Memory"))
                .andExpect(jsonPath("$.description").value("SSDs, NVMe, and RAM"));

        // 3. Delete (204 No Content)
        mockMvc.perform(delete(CATEGORIES_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isNoContent());

        // 4. Verify physical removal (404 Not Found)
        mockMvc.perform(get(CATEGORIES_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("DELETE /categories/{id} with ROLE_USER should return 403 and keep record in DB")
    void delete_ShouldReturn403Forbidden_WhenAuthenticatedAsUser() throws Exception {
        CategoryResponse created = createCategoryAsAdmin("Audio", "Headsets and microphones");

        mockMvc.perform(delete(CATEGORIES_URL + "/{id}", created.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(userToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").isString());

        assertThat(categoryRepository.existsById(created.getId())).isTrue();
    }

    @Test
    @DisplayName("POST /categories with duplicate name should return 409 Conflict")
    void create_ShouldReturn409Conflict_WhenCategoryNameAlreadyExists() throws Exception {
        createCategoryAsAdmin("Networking", "Routers and switches");

        CategoryRequest duplicateRequest = new CategoryRequest("Networking", "Duplicate entry");

        mockMvc.perform(post(CATEGORIES_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateRequest)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    @DisplayName("POST /categories with blank name should return 400 Bad Request")
    void create_ShouldReturn400BadRequest_WhenCategoryNameIsBlank() throws Exception {
        CategoryRequest invalidRequest = new CategoryRequest("   ", "Invalid category");

        mockMvc.perform(post(CATEGORIES_URL)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.name").exists());
    }

    // --- Helper methods ---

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