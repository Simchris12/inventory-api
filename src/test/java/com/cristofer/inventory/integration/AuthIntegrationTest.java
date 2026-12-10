package com.cristofer.inventory.integration;

import com.cristofer.inventory.dto.request.LoginRequest;
import com.cristofer.inventory.dto.request.RegisterRequest;
import com.cristofer.inventory.model.enums.Role;
import com.cristofer.inventory.model.User;
import com.cristofer.inventory.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    private static final String REGISTER_URL = "/api/v1/auth/register";
    private static final String LOGIN_URL = "/api/v1/auth/login";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.admin.username}")
    private String adminUsername;

    @Value("${app.admin.password}")
    private String adminPassword;

    @BeforeEach
    void cleanUpTestUsers() {
        // Remove only test-created users while keeping the seeded admin user intact
        List<User> testUsers = userRepository.findAll().stream()
                .filter(user -> !adminUsername.equals(user.getUsername()))
                .toList();
        userRepository.deleteAll(testUsers);
    }

    @Test
    @DisplayName("POST /api/v1/auth/register should create a USER with encrypted password and return 201 with JWT")
    void register_ShouldCreateUserWithUserRoleAndReturn201WithToken() throws Exception {
        RegisterRequest request = RegisterRequest.builder()
                .username("johndoe")
                .email("johndoe@example.com")
                .password("SecurePass123!")
                .build();

        mockMvc.perform(post(REGISTER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.token", not(emptyString())));

        User savedUser = userRepository.findByUsername("johndoe").orElseThrow();
        assertThat(savedUser.getEmail()).isEqualTo("johndoe@example.com");
        assertThat(savedUser.getRole()).isEqualTo(Role.USER);
        assertThat(savedUser.getPassword()).isNotEqualTo("SecurePass123!");
        assertThat(passwordEncoder.matches("SecurePass123!", savedUser.getPassword())).isTrue();
    }

    @Test
    @DisplayName("POST /api/v1/auth/register should return 409 Conflict when username already exists")
    void register_ShouldReturn409Conflict_WhenUsernameAlreadyExists() throws Exception {
        RegisterRequest firstRequest = RegisterRequest.builder()
                .username("duplicateuser")
                .email("first@example.com")
                .password("SecurePass123!")
                .build();

        RegisterRequest secondRequest = RegisterRequest.builder()
                .username("duplicateuser")
                .email("second@example.com")
                .password("SecurePass123!")
                .build();

        mockMvc.perform(post(REGISTER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstRequest)))
                .andExpect(status().isCreated());

        mockMvc.perform(post(REGISTER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secondRequest)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("POST /api/v1/auth/register should return 409 Conflict when email already exists")
    void register_ShouldReturn409Conflict_WhenEmailAlreadyExists() throws Exception {
        RegisterRequest firstRequest = RegisterRequest.builder()
                .username("userone")
                .email("shared@example.com")
                .password("SecurePass123!")
                .build();

        RegisterRequest secondRequest = RegisterRequest.builder()
                .username("usertwo")
                .email("shared@example.com")
                .password("SecurePass123!")
                .build();

        mockMvc.perform(post(REGISTER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(firstRequest)))
                .andExpect(status().isCreated());

        mockMvc.perform(post(REGISTER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secondRequest)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("POST /api/v1/auth/register should return 400 Bad Request when fields fail validation")
    void register_ShouldReturn400BadRequest_WhenRequestIsInvalid() throws Exception {
        RegisterRequest invalidRequest = RegisterRequest.builder()
                .username("ab")
                .email("invalid-email")
                .password("123")
                .build();

        mockMvc.perform(post(REGISTER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.username").exists())
                .andExpect(jsonPath("$.email").exists())
                .andExpect(jsonPath("$.password").exists());
    }

    @Test
    @DisplayName("POST /api/v1/auth/login should return 200 OK with JWT when credentials are valid")
    void login_ShouldReturn200WithToken_WhenCredentialsAreValid() throws Exception {
        RegisterRequest registerRequest = RegisterRequest.builder()
                .username("loginuser")
                .email("loginuser@example.com")
                .password("SecurePass123!")
                .build();

        mockMvc.perform(post(REGISTER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated());

        LoginRequest loginRequest = LoginRequest.builder()
                .username("loginuser")
                .password("SecurePass123!")
                .build();

        mockMvc.perform(post(LOGIN_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.token", not(emptyString())));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login should authenticate the seeded ADMIN user")
    void login_ShouldReturn200WithToken_ForSeededAdminUser() throws Exception {
        LoginRequest adminLogin = LoginRequest.builder()
                .username(adminUsername)
                .password(adminPassword)
                .build();

        mockMvc.perform(post(LOGIN_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.token", not(emptyString())));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login should return 401 Unauthorized when password is wrong")
    void login_ShouldReturn401Unauthorized_WhenPasswordIsInvalid() throws Exception {
        LoginRequest invalidLogin = LoginRequest.builder()
                .username(adminUsername)
                .password("WrongPassword!")
                .build();

        mockMvc.perform(post(LOGIN_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.timestamp").exists());
    }
}