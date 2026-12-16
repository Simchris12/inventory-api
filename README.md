# Inventory Management REST API

[![Java CI with Maven & PostgreSQL](https://github.com/Simchris12/inventory-api/actions/workflows/ci.yml/badge.svg)](https://github.com/Simchris12/inventory-api/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen)
![Spring Security](https://img.shields.io/badge/Spring%20Security-7.1-blue)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)
![Docker](https://img.shields.io/badge/Docker-Ready-2496ED)

Production-style RESTful API for product and category inventory management built with Java 21, Spring Boot, Spring Security (JWT + RBAC), PostgreSQL, and Docker. The project follows layered architecture, clean DTO mapping, global exception handling, file storage with persistent volumes, and automated unit and integration testing in GitHub Actions.

---

## Key Features

* **Stateless JWT Authentication:** User registration and login endpoints powered by Auth0 `java-jwt` and BCrypt password hashing.
* **Role-Based Access Control (RBAC):** Method-level authorization (`@EnableMethodSecurity` and `@PreAuthorize`) separating `ROLE_ADMIN` write privileges from `ROLE_USER` read access.
* **Idempotent Admin Seeding:** Startup `CommandLineRunner` (`AdminDataInitializer`) that safely provisions the initial administrator account from environment variables without duplicating records across restarts.
* **Product & Category Management:** Full CRUD operations with `@ManyToOne` relational mapping, JPA auditing timestamps (`createdAt`, `updatedAt`), pagination, sorting, and case-insensitive name filtering.
* **Secure Image Upload & Serving:** Multipart image uploads (JPEG, PNG, WEBP up to 5 MB) stored on disk with UUID filenames, MIME validation, path traversal protection, and public read access.
* **Standardized Error Handling:** Centralized `@RestControllerAdvice` (`GlobalExceptionHandler`) returning consistent JSON error payloads and accurate HTTP semantics (`400`, `401`, `403`, `404`, `409`).
* **Interactive API Documentation:** OpenAPI 3 / Swagger UI configured with Bearer JWT authentication and reverse-proxy header forwarding support.
* **Automated CI Pipeline:** 46 unit and integration tests (JUnit 5, Mockito, Spring `MockMvc`) executed automatically on every push and pull request against a live PostgreSQL 16 service container.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Language & Runtime** | Java 21 |
| **Framework** | Spring Boot 4.1.0 (Web MVC, Data JPA, Validation) |
| **Security** | Spring Security 7.1, Auth0 `java-jwt` 4.4.0, BCrypt |
| **Database** | PostgreSQL 16, Hibernate 7.4 |
| **API Documentation** | Springdoc OpenAPI / Swagger UI 2.8.6 |
| **Testing** | JUnit 5, Mockito, AssertJ, Spring `MockMvc` |
| **Containerization & CI** | Docker, Docker Compose (multi-stage build), GitHub Actions |

---

## Architecture Overview

```text
Client (Swagger UI / REST Client)
        |
        v
[ SecurityFilterChain -> JwtAuthenticationFilter ]
   |-- Public: /api/v1/auth/**, /swagger-ui/**, /v3/api-docs/**, GET /api/products/images/**
   |-- Protected: RBAC via @PreAuthorize (ROLE_ADMIN / ROLE_USER)
        |
        v
[ Controllers ] (AuthController, CategoryController, ProductController)
        |
        v
[ Services ] (AuthService, CategoryService, ProductService, FileStorageService, JwtService)
        |
        +---> [ Local / Docker Volume Storage ] (/app/uploads)
        |
        v
[ Spring Data JPA Repositories ] (UserRepository, CategoryRepository, ProductRepository)
        |
        v
[ PostgreSQL 16 ] (users, categories, products)
```

---

## Getting Started

### Prerequisites

* **Option 1 (Docker):** Docker and Docker Compose installed.
* **Option 2 (Local):** JDK 21, Maven (or included `./mvnw` wrapper), and PostgreSQL 16+.

### Environment Variables

Configure the following environment variables in your `.env` file (for Docker Compose) or in your IDE run configuration:

| Variable | Description | Example / Default |
| :--- | :--- | :--- |
| `DB_URL` | JDBC connection URL for PostgreSQL | `jdbc:postgresql://localhost:5433/inventory_db` |
| `DB_USERNAME` | PostgreSQL database user | `postgres` |
| `DB_PASSWORD` | PostgreSQL database password (required) | `your_secure_password` |
| `JWT_SECRET` | Secret key used to sign JWT tokens (min. 32 chars, required) | `replace-with-a-strong-32-char-secret-key` |
| `JWT_EXPIRATION` | Token expiration time in milliseconds | `86400000` (24 hours) |
| `FILE_UPLOAD_DIR` | Directory path for uploaded product images | `uploads` |
| `ADMIN_USERNAME` | Initial administrator username seeded at startup | `admin` |
| `ADMIN_EMAIL` | Initial administrator email seeded at startup | `admin@inventory.com` |
| `ADMIN_PASSWORD` | Initial administrator password (skipped if empty) | `AdminPass123!` |

---

### Run with Docker Compose (Recommended)

1. Clone the repository:
   ```bash
   git clone https://github.com/Simchris12/inventory-api.git
   cd inventory-api
   ```

2. Create a `.env` file in the project root with your database, JWT, and initial admin credentials:
   ```env
   POSTGRES_DB=inventory_db
   POSTGRES_USER=postgres
   POSTGRES_PASSWORD=your_secure_password
   JWT_SECRET=replace-with-a-strong-32-char-secret-key
   ADMIN_USERNAME=admin
   ADMIN_EMAIL=admin@inventory.com
   ADMIN_PASSWORD=AdminPass123!
   ```

3. Build and start the containers:
   ```bash
   docker compose up --build -d
   ```

4. Access the API and interactive Swagger documentation:
   * **Swagger UI:** `http://localhost:8080/swagger-ui.html`
   * **OpenAPI Spec:** `http://localhost:8080/v3/api-docs`

### Run Locally with Maven

1. Create a PostgreSQL database named `inventory_db`.
2. Export the required environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_USERNAME`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`).
3. Start the application:
   ```bash
   ./mvnw spring-boot:run
   ```

---

## API Endpoints

### Authentication (`/api/v1/auth`)

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | Register a new account (`ROLE_USER`) and return a JWT |
| `POST` | `/api/v1/auth/login` | Public | Authenticate user credentials and return a JWT |

### Categories (`/categories`)

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/categories` | `USER`, `ADMIN` | Retrieve all product categories |
| `GET` | `/categories/{id}` | `USER`, `ADMIN` | Retrieve a category by ID |
| `POST` | `/categories` | `ADMIN` | Create a new category |
| `PUT` | `/categories/{id}` | `ADMIN` | Update an existing category |
| `DELETE` | `/categories/{id}` | `ADMIN` | Delete a category by ID |

### Products (`/api/products`)

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/products` | `USER`, `ADMIN` | List products with pagination (`page`, `size`, `sort`) and optional `?name=` filter |
| `GET` | `/api/products/{id}` | `USER`, `ADMIN` | Retrieve a product by ID |
| `POST` | `/api/products` | `ADMIN` | Create a new product linked to an existing category |
| `PUT` | `/api/products/{id}` | `ADMIN` | Update an existing product |
| `DELETE` | `/api/products/{id}` | `ADMIN` | Delete a product by ID |
| `POST` | `/api/products/{id}/image` | `ADMIN` | Upload or replace a product image (`multipart/form-data`, field: `file`) |
| `GET` | `/api/products/images/{fileName}` | Public | Download or view a stored product image |

---

## Running Automated Tests

The test suite includes 46 unit and integration tests covering business logic, file storage, JWT authentication, RBAC rules (`401` vs. `403`), validation constraints, and PostgreSQL persistence.

1. Create an isolated test database in PostgreSQL:
   ```sql
   CREATE DATABASE inventory_test_db;
   ```
2. Run the full test suite using the `test` profile (`src/test/resources/application-test.yml`):
   ```bash
   ./mvnw test
   ```

---

## Author

**Cristofer Alexander Castillo Henríquez**
* GitHub: [@Simchris12](https://github.com/Simchris12)
