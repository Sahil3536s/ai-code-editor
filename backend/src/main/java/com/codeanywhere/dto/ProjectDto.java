package com.codeanywhere.dto;

import com.codeanywhere.entity.Project;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjectDto(
        UUID id,
        String name,
        String description,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt,
        List<ProjectFileDto> files
) {
    public static ProjectDto summary(Project project) {
        return new ProjectDto(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getOwner().getId(),
                project.getCreatedAt(),
                project.getUpdatedAt(),
                null
        );
    }

    public static ProjectDto detail(Project project) {
        List<ProjectFileDto> fileDtos = project.getFiles().stream()
                .map(ProjectFileDto::from)
                .toList();
        return new ProjectDto(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getOwner().getId(),
                project.getCreatedAt(),
                project.getUpdatedAt(),
                fileDtos
        );
    }
}
