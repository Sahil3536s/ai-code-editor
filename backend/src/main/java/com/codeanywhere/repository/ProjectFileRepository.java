package com.codeanywhere.repository;

import com.codeanywhere.entity.ProjectFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectFileRepository extends JpaRepository<ProjectFile, UUID> {
    Optional<ProjectFile> findByIdAndProjectId(UUID id, UUID projectId);
    boolean existsByProjectIdAndFilePath(UUID projectId, String filePath);
    List<ProjectFile> findAllByProjectIdOrderByFilePathAsc(UUID projectId);
}
