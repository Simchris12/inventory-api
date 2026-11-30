package com.cristofer.inventory.service.impl;

import com.cristofer.inventory.dto.request.ProductRequest;
import com.cristofer.inventory.dto.response.ProductResponse;
import com.cristofer.inventory.entity.Category;
import com.cristofer.inventory.entity.Product;
import com.cristofer.inventory.exception.ResourceNotFoundException;
import com.cristofer.inventory.mapper.ProductMapper;
import com.cristofer.inventory.repository.CategoryRepository;
import com.cristofer.inventory.repository.ProductRepository;
import com.cristofer.inventory.service.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class) // Enables Mockito annotations for this test class
class ProductServiceImplTest {

    @Mock
    private ProductRepository productRepository; // Database repository mock

    @Mock
    private ProductMapper productMapper; // Mapper mock

    @Mock
    private CategoryRepository categoryRepository; // Category repository mock

    @Mock
    private FileStorageService fileStorageService; // File storage service mock

    @InjectMocks
    private ProductServiceImpl productService; // The real service under test

    private ProductRequest request;
    private Product product;
    private Category category;

    @BeforeEach
    void setUp() {
        // Initialize test category
        category = new Category();
        category.setId(1L);
        category.setName("Peripherals");

        // Initialize test product request
        request = new ProductRequest();
        request.setName("Mechanical Keyboard");
        request.setPrice(new BigDecimal("89.99"));
        request.setStock(25);
        request.setCategoryId(1L);

        // Initialize test product entity
        product = new Product();
        product.setId(1L);
        product.setName("Mechanical Keyboard");
        product.setPrice(new BigDecimal("89.99"));
        product.setStock(25);
        product.setCategory(category);
    }

    @Test
    void findById_ShouldReturnProductResponse_WhenProductExists() {
        // 1. ARRANGE
        Long productId = 1L;
        Product mockProduct = new Product();
        mockProduct.setId(productId);
        mockProduct.setName("Gaming Mouse");
        mockProduct.setPrice(new BigDecimal("50.00"));
        mockProduct.setStock(10);

        ProductResponse mockResponse = new ProductResponse();
        mockResponse.setId(productId);
        mockResponse.setName("Gaming Mouse");
        mockResponse.setPrice(new BigDecimal("50.00"));
        mockResponse.setStock(10);

        when(productRepository.findById(productId)).thenReturn(Optional.of(mockProduct));
        when(productMapper.toResponse(mockProduct)).thenReturn(mockResponse);

        // 2. ACT
        ProductResponse result = productService.findById(productId);

        // 3. ASSERT
        assertNotNull(result);
        assertEquals("Gaming Mouse", result.getName());
        assertEquals(new BigDecimal("50.00"), result.getPrice());
        verify(productRepository, times(1)).findById(productId);
    }

    @Test
    void findById_ShouldThrowResourceNotFoundException_WhenProductDoesNotExist() {
        // 1. ARRANGE
        Long nonExistentId = 99L;
        when(productRepository.findById(nonExistentId)).thenReturn(Optional.empty());

        // 2 & 3. ACT & ASSERT
        assertThrows(ResourceNotFoundException.class, () -> productService.findById(nonExistentId));

        verify(productRepository, times(1)).findById(nonExistentId);
        verify(productMapper, never()).toResponse(any());
    }

    @Test
    void create_ShouldReturnProductResponse_WhenNameIsUnique() {
        // 1. ARRANGE
        ProductRequest createRequest = new ProductRequest();
        createRequest.setName("Mechanical Keyboard");
        createRequest.setPrice(new BigDecimal("120.00"));
        createRequest.setStock(15);
        createRequest.setCategoryId(1L);

        Product productEntity = new Product();
        productEntity.setName("Mechanical Keyboard");
        productEntity.setPrice(new BigDecimal("120.00"));
        productEntity.setStock(15);

        Product savedProduct = new Product();
        savedProduct.setId(2L);
        savedProduct.setName("Mechanical Keyboard");
        savedProduct.setPrice(new BigDecimal("120.00"));
        savedProduct.setStock(15);
        savedProduct.setCategory(category);

        ProductResponse expectedResponse = new ProductResponse();
        expectedResponse.setId(2L);
        expectedResponse.setName("Mechanical Keyboard");

        when(productRepository.existsByName(createRequest.getName())).thenReturn(false);
        when(categoryRepository.findById(createRequest.getCategoryId())).thenReturn(Optional.of(category));
        when(productMapper.toEntity(createRequest)).thenReturn(productEntity);
        when(productRepository.save(productEntity)).thenReturn(savedProduct);
        when(productMapper.toResponse(savedProduct)).thenReturn(expectedResponse);

        // 2. ACT
        ProductResponse result = productService.create(createRequest);

        // 3. ASSERT
        assertNotNull(result);
        assertEquals(2L, result.getId());
        assertEquals("Mechanical Keyboard", result.getName());
        verify(categoryRepository, times(1)).findById(1L);
    }

    @Test
    void update_ShouldReturnProductResponse_WhenDataIsValid() {
        // 1. ARRANGE
        Long productId = 1L;
        ProductRequest updateRequest = new ProductRequest();
        updateRequest.setName("New Keyboard");
        updateRequest.setPrice(new BigDecimal("150.00"));
        updateRequest.setStock(20);
        updateRequest.setCategoryId(1L);

        Product existingProduct = new Product();
        existingProduct.setId(productId);
        existingProduct.setName("Old Keyboard");

        Product updatedProduct = new Product();
        updatedProduct.setId(productId);
        updatedProduct.setName("New Keyboard");
        updatedProduct.setCategory(category);

        ProductResponse expectedResponse = new ProductResponse();
        expectedResponse.setId(productId);
        expectedResponse.setName("New Keyboard");

        when(productRepository.findById(productId)).thenReturn(Optional.of(existingProduct));
        when(productRepository.existsByName(updateRequest.getName())).thenReturn(false);
        when(categoryRepository.findById(updateRequest.getCategoryId())).thenReturn(Optional.of(category));
        when(productRepository.save(existingProduct)).thenReturn(updatedProduct);
        when(productMapper.toResponse(updatedProduct)).thenReturn(expectedResponse);

        // 2. ACT
        ProductResponse result = productService.update(productId, updateRequest);

        // 3. ASSERT
        assertNotNull(result);
        assertEquals("New Keyboard", result.getName());
        verify(categoryRepository, times(1)).findById(1L);
    }

    @Test
    void delete_ShouldDeleteProductAndAssociatedImage_WhenProductExists() {
        // 1. ARRANGE
        Long productId = 1L;
        product.setImageUrl("/api/products/images/old-image.png");

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        doNothing().when(fileStorageService).deleteFile("old-image.png");
        doNothing().when(productRepository).delete(product);

        // 2. ACT
        productService.delete(productId);

        // 3. ASSERT
        verify(productRepository, times(1)).findById(productId);
        verify(fileStorageService, times(1)).deleteFile("old-image.png");
        verify(productRepository, times(1)).delete(product);
    }

    @Test
    void findAll_ShouldReturnPaginatedProducts_WhenNoNameFilterIsProvided() {
        // 1. ARRANGE
        Pageable pageable = PageRequest.of(0, 10);
        Product mockProduct = new Product();
        ProductResponse response = new ProductResponse();
        Page<Product> productPage = new PageImpl<>(List.of(mockProduct));

        when(productRepository.findAll(pageable)).thenReturn(productPage);
        when(productMapper.toResponse(mockProduct)).thenReturn(response);

        // 2. ACT
        Page<ProductResponse> result = productService.findAll(null, pageable);

        // 3. ASSERT
        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        verify(productRepository, times(1)).findAll(pageable);
    }

    @Test
    void uploadImage_ShouldStoreImageAndUpdateProduct_WhenProductHasNoPreviousImage() {
        // 1. ARRANGE
        Long productId = 1L;
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "keyboard.png",
                "image/png",
                "fake-image-bytes".getBytes()
        );

        ProductResponse expectedResponse = new ProductResponse();
        expectedResponse.setId(productId);
        expectedResponse.setImageUrl("/api/products/images/new-uuid.png");

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(fileStorageService.storeFile(file)).thenReturn("new-uuid.png");
        when(productRepository.save(product)).thenReturn(product);
        when(productMapper.toResponse(product)).thenReturn(expectedResponse);

        // 2. ACT
        ProductResponse result = productService.uploadImage(productId, file);

        // 3. ASSERT
        assertNotNull(result);
        assertEquals("/api/products/images/new-uuid.png", result.getImageUrl());
        assertEquals("/api/products/images/new-uuid.png", product.getImageUrl());
        verify(fileStorageService, times(1)).storeFile(file);
        verify(fileStorageService, never()).deleteFile(any());
        verify(productRepository, times(1)).save(product);
    }

    @Test
    void uploadImage_ShouldDeleteOldImageAndStoreNewOne_WhenProductAlreadyHasImage() {
        // 1. ARRANGE
        Long productId = 1L;
        product.setImageUrl("/api/products/images/old-uuid.png");

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "keyboard-v2.png",
                "image/png",
                "new-image-bytes".getBytes()
        );

        ProductResponse expectedResponse = new ProductResponse();
        expectedResponse.setId(productId);
        expectedResponse.setImageUrl("/api/products/images/new-uuid.png");

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(fileStorageService.storeFile(file)).thenReturn("new-uuid.png");
        when(productRepository.save(product)).thenReturn(product);
        when(productMapper.toResponse(product)).thenReturn(expectedResponse);

        // 2. ACT
        ProductResponse result = productService.uploadImage(productId, file);

        // 3. ASSERT
        assertNotNull(result);
        assertEquals("/api/products/images/new-uuid.png", product.getImageUrl());
        verify(fileStorageService, times(1)).storeFile(file);
        verify(fileStorageService, times(1)).deleteFile("old-uuid.png");
        verify(productRepository, times(1)).save(product);
    }

    @Test
    void uploadImage_ShouldThrowResourceNotFoundException_WhenProductDoesNotExist() {
        // 1. ARRANGE
        Long nonExistentId = 99L;
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "keyboard.png",
                "image/png",
                "fake-image-bytes".getBytes()
        );

        when(productRepository.findById(nonExistentId)).thenReturn(Optional.empty());

        // 2 & 3. ACT & ASSERT
        assertThrows(ResourceNotFoundException.class, () -> productService.uploadImage(nonExistentId, file));

        verify(fileStorageService, never()).storeFile(any());
        verify(productRepository, never()).save(any());
    }
}