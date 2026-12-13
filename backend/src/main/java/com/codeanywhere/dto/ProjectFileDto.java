package com.codeanywhere.dto;

import com.codeanywhere.entity.ProjectFile;
import java.time.Instant;
import java.util.UUID;

public record ProjectFileDto(
        UUID id,
        String fileName,
        String filePath,
        String content,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProjectFileDto from(ProjectFile file) {
        return new ProjectFileDto(
                file.getId(),
                file.getFileName(),
                file.getFilePath(),
                file.getContent(),
                file.getCreatedAt(),
                file.getUpdatedAt()
        );
    }
}
