package com.cristofer.inventory.service;

import com.cristofer.inventory.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    private FileStorageService fileStorageService;

    @BeforeEach
    void setUp() {
        fileStorageService = new FileStorageService(tempDir.toString());
    }

    @Test
    void storeFile_ShouldStoreValidPngFileAndReturnUniqueName() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "keyboard.png",
                "image/png",
                "fake-image-content".getBytes()
        );

        String storedFileName = fileStorageService.storeFile(file);

        assertNotNull(storedFileName);
        assertTrue(storedFileName.endsWith(".png"));
        assertNotEquals("keyboard.png", storedFileName);
        assertTrue(Files.exists(tempDir.resolve(storedFileName)));
    }

    @Test
    void storeFile_ShouldThrowException_WhenFileIsEmpty() {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file",
                "empty.png",
                "image/png",
                new byte[0]
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> fileStorageService.storeFile(emptyFile)
        );

        assertEquals("Failed to store empty file.", exception.getMessage());
    }

    @Test
    void storeFile_ShouldThrowException_WhenContentTypeIsNotAllowed() {
        MockMultipartFile pdfFile = new MockMultipartFile(
                "file",
                "document.pdf",
                "application/pdf",
                "fake-pdf-content".getBytes()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> fileStorageService.storeFile(pdfFile)
        );

        assertTrue(exception.getMessage().contains("Invalid file type"));
    }

    @Test
    void loadFileAsResource_ShouldReturnReadableResource_WhenFileExists() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "mouse.jpg",
                "image/jpeg",
                "fake-jpg-content".getBytes()
        );
        String storedFileName = fileStorageService.storeFile(file);

        Resource resource = fileStorageService.loadFileAsResource(storedFileName);

        assertNotNull(resource);
        assertTrue(resource.exists());
        assertTrue(resource.isReadable());
    }

    @Test
    void loadFileAsResource_ShouldThrowResourceNotFound_WhenFileDoesNotExist() {
        assertThrows(
                ResourceNotFoundException.class,
                () -> fileStorageService.loadFileAsResource("non-existent-image.png")
        );
    }

    @Test
    void loadFileAsResource_ShouldThrowException_WhenPathTraversalAttempted() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> fileStorageService.loadFileAsResource("../secret.txt")
        );

        assertEquals("Invalid file path.", exception.getMessage());
    }

    @Test
    void deleteFile_ShouldRemoveExistingFileFromDisk() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "headset.webp",
                "image/webp",
                "fake-webp-content".getBytes()
        );
        String storedFileName = fileStorageService.storeFile(file);
        assertTrue(Files.exists(tempDir.resolve(storedFileName)));

        fileStorageService.deleteFile(storedFileName);

        assertFalse(Files.exists(tempDir.resolve(storedFileName)));
    }
}