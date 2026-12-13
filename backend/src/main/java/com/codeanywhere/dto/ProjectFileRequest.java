package com.codeanywhere.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectFileRequest(
        @NotBlank(message = "File name is required")
        @Size(max = 255, message = "File name must be at most 255 characters")
        String fileName,

        @NotBlank(message = "File path is required")
        @Size(max = 500, message = "File path must be at most 500 characters")
        String filePath,

        @Size(max = 204_800, message = "File content exceeds maximum size of 200 KB")
        String content
) {}
