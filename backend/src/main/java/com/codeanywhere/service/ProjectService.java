package com.codeanywhere.service;

import com.codeanywhere.dto.ProjectDto;
import com.codeanywhere.dto.ProjectFileDto;
import com.codeanywhere.dto.ProjectFileRequest;
import com.codeanywhere.dto.ProjectRequest;
import com.codeanywhere.entity.Project;
import com.codeanywhere.entity.ProjectFile;
import com.codeanywhere.entity.User;
import com.codeanywhere.exception.ConflictException;
import com.codeanywhere.exception.ExecutionValidationException;
import com.codeanywhere.exception.ForbiddenOperationException;
import com.codeanywhere.exception.ResourceNotFoundException;
import com.codeanywhere.repository.ProjectFileRepository;
import com.codeanywhere.repository.ProjectRepository;
import com.codeanywhere.repository.UserRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Profile("!worker")
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectFileRepository fileRepository;
    private final UserRepository userRepository;

    public ProjectService(
            ProjectRepository projectRepository,
            ProjectFileRepository fileRepository,
            UserRepository userRepository
    ) {
        this.projectRepository = projectRepository;
        this.fileRepository = fileRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ProjectDto createProject(UUID ownerId, ProjectRequest request) {
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        Project project = new Project();
        project.setName(request.name().trim());
        project.setDescription(request.description() == null ? null : request.description().trim());
        project.setOwner(owner);

        Project saved = projectRepository.save(project);
        return ProjectDto.detail(saved);
    }

    @Transactional(readOnly = true)
    public List<ProjectDto> listUserProjects(UUID ownerId) {
        return projectRepository.findAllByOwnerIdOrderByUpdatedAtDesc(ownerId).stream()
                .map(ProjectDto::summary)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectDto getProject(UUID ownerId, UUID projectId) {
        Project project = projectRepository.findWithFilesById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        verifyOwnership(project, ownerId);
        return ProjectDto.detail(project);
    }

    @Transactional
    public ProjectDto updateProject(UUID ownerId, UUID projectId, ProjectRequest request) {
        Project project = loadOwnedProject(ownerId, projectId);
        project.setName(request.name().trim());
        project.setDescription(request.description() == null ? null : request.description().trim());
        Project saved = projectRepository.save(project);
        return ProjectDto.summary(saved);
    }

    @Transactional
    public void deleteProject(UUID ownerId, UUID projectId) {
        Project project = loadOwnedProject(ownerId, projectId);
        projectRepository.delete(project);
    }

    @Transactional
    public ProjectFileDto addFile(UUID ownerId, UUID projectId, ProjectFileRequest request) {
        Project project = loadOwnedProject(ownerId, projectId);
        String cleanPath = sanitizeFilePath(request.filePath());
        String cleanName = sanitizeFileName(request.fileName());

        if (fileRepository.existsByProjectIdAndFilePath(projectId, cleanPath)) {
            throw new ConflictException("A file already exists at path: " + cleanPath);
        }

        ProjectFile file = new ProjectFile();
        file.setProject(project);
        file.setFileName(cleanName);
        file.setFilePath(cleanPath);
        file.setContent(request.content() == null ? "" : request.content());
        project.getFiles().add(file);

        ProjectFile saved = fileRepository.save(file);
        return ProjectFileDto.from(saved);
    }

    @Transactional
    public ProjectFileDto updateFile(UUID ownerId, UUID projectId, UUID fileId, ProjectFileRequest request) {
        loadOwnedProject(ownerId, projectId);
        ProjectFile file = fileRepository.findByIdAndProjectId(fileId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found."));

        String cleanPath = sanitizeFilePath(request.filePath());
        if (!cleanPath.equals(file.getFilePath())
                && fileRepository.existsByProjectIdAndFilePath(projectId, cleanPath)) {
            throw new ConflictException("A file already exists at path: " + cleanPath);
        }

        file.setFileName(sanitizeFileName(request.fileName()));
        file.setFilePath(cleanPath);
        file.setContent(request.content() == null ? "" : request.content());

        ProjectFile saved = fileRepository.save(file);
        return ProjectFileDto.from(saved);
    }

    @Transactional
    public void deleteFile(UUID ownerId, UUID projectId, UUID fileId) {
        loadOwnedProject(ownerId, projectId);
        ProjectFile file = fileRepository.findByIdAndProjectId(fileId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found."));
        fileRepository.delete(file);
    }

    private Project loadOwnedProject(UUID ownerId, UUID projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        verifyOwnership(project, ownerId);
        return project;
    }

    private static void verifyOwnership(Project project, UUID ownerId) {
        if (!project.getOwner().getId().equals(ownerId)) {
            throw new ForbiddenOperationException("You do not have permission to access this project.");
        }
    }

    private static String sanitizeFileName(String rawName) {
        String trimmed = rawName.trim();
        if (trimmed.isEmpty() || ".".equals(trimmed) || trimmed.contains("/")
                || trimmed.contains("\\") || trimmed.contains("..") || hasControlChars(trimmed)) {
            throw new ExecutionValidationException("INVALID_REQUEST", "Invalid file name.");
        }
        return trimmed;
    }

    private static String sanitizeFilePath(String rawPath) {
        String normalized = rawPath.trim().replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (normalized.isEmpty() || ".".equals(normalized) || normalized.contains("..")
                || normalized.contains("//") || hasControlChars(normalized)) {
            throw new ExecutionValidationException("INVALID_REQUEST", "Invalid file path.");
        }
        return normalized;
    }

    private static boolean hasControlChars(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
