package com.cristofer.inventory.controller;

import com.cristofer.inventory.dto.request.ProductRequest;
import com.cristofer.inventory.dto.response.ProductResponse;
import com.cristofer.inventory.service.FileStorageService;
import com.cristofer.inventory.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/products")
@Tag(name = "products", description = "CRUD operations for the inventory management.")
public class ProductController {

    private final ProductService productService;
    private final FileStorageService fileStorageService;

    public ProductController(ProductService productService, FileStorageService fileStorageService) {
        this.productService = productService;
        this.fileStorageService = fileStorageService;
    }


    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a new product", description = "Register a new product in the system. " +
            "The name of the product must be unique to proceed.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Product created successfully."),
            @ApiResponse(responseCode = "400", description = "Invalid input data. (Example: negative price.)"),
            @ApiResponse(responseCode = "409", description = "Conflict: A product with the same name already exists."),
            @ApiResponse(responseCode = "403", description = "Forbidden: Requires ADMIN role.")
    })
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        ProductResponse response = productService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }



    @GetMapping
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @Operation(summary = "Get all products (Paginated & Filtered)", description = "Retrieves a paginated and sorted " +
            "list of products. Optionally filters by partial product name (case-insensitive).")
    @ApiResponse(responseCode = "200", description = "Paginated product list successfully retrieved")
    public ResponseEntity<Page<ProductResponse>> findAll(
            @Parameter(description = "Optional filter by product name (partial match, case-insensitive)")
            @RequestParam(required = false) String name,
            @ParameterObject @PageableDefault(page = 0, size = 10, sort = "id") Pageable pageable) {
        Page<ProductResponse> response = productService.findAll(name, pageable);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }


    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @Operation(summary = "Retrieve a product by ID", description = "Retrieves and returns the details of a specific " +
            "product using its unique identifier.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Product found."),
            @ApiResponse(responseCode = "404", description = "Product not found.")
    })
    public ResponseEntity<ProductResponse> findById(@PathVariable Long id) {
        ProductResponse response = productService.findById(id);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }


    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a product", description = "Update the details of an existing product. The new name must" +
            " not match that of another product already registered.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Product updated successfully."),
            @ApiResponse(responseCode = "400", description = "Invalid input data."),
            @ApiResponse(responseCode = "404", description = "Product not found."),
            @ApiResponse(responseCode = "409", description = "Conflict: Another product with that name already exists."),
            @ApiResponse(responseCode = "403", description = "Forbidden: Requires ADMIN role.")
    })
    public ResponseEntity<ProductResponse> update(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        ProductResponse response = productService.update(id, request);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }


    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Upload product image",
            description = "Uploads or replaces an image (JPEG, PNG, WEBP) for an existing product."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Product image uploaded successfully."),
            @ApiResponse(responseCode = "400", description = "Invalid file type or empty file."),
            @ApiResponse(responseCode = "404", description = "Product not found."),
            @ApiResponse(responseCode = "403", description = "Forbidden: Requires ADMIN role.")
    })
    public ResponseEntity<ProductResponse> uploadProductImage(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(productService.uploadImage(id, file));
    }

    @GetMapping("/images/{fileName:.+}")
    @Operation(
            summary = "Get product image",
            description = "Retrieves a stored product image by its filename."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Image retrieved successfully."),
            @ApiResponse(responseCode = "404", description = "Image not found.")
    })
    public ResponseEntity<Resource> getProductImage(@PathVariable String fileName) {
        Resource resource = fileStorageService.loadFileAsResource(fileName);
        MediaType mediaType = MediaTypeFactory.getMediaType(resource)
                .orElse(MediaType.APPLICATION_OCTET_STREAM);

        return ResponseEntity.ok()
                .contentType(mediaType)
                .body(resource);
    }


    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete a product", description = "Physically remove a product from the inventory using its" +
            " unique identifier.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Product successfully removed. (No content)."),
            @ApiResponse(responseCode = "404", description = "Product not found."),
            @ApiResponse(responseCode = "403", description = "Forbidden: Requires ADMIN role.")
    })
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        productService.delete(id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}