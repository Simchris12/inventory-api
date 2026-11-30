package com.cristofer.inventory.service;

import com.cristofer.inventory.dto.request.ProductRequest;
import com.cristofer.inventory.dto.response.ProductResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

public interface ProductService {
    ProductResponse create(ProductRequest request);
    Page<ProductResponse> findAll(String name, Pageable pageable);
    ProductResponse findById(Long id);
    ProductResponse update(Long id, ProductRequest request);
    ProductResponse uploadImage(Long id, MultipartFile file);
    void delete(Long id);
}
