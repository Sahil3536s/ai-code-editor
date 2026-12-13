package com.codeanywhere.controller;

import com.codeanywhere.dto.ProjectDto;
import com.codeanywhere.dto.ProjectFileDto;
import com.codeanywhere.dto.ProjectFileRequest;
import com.codeanywhere.dto.ProjectRequest;
import com.codeanywhere.security.UserPrincipal;
import com.codeanywhere.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
@Profile("!worker")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Projects", description = "User-owned projects and multi-file management")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    @Operation(summary = "Create a new project")
    public ResponseEntity<ProjectDto> createProject(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ProjectRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectService.createProject(principal.getId(), request));
    }

    @GetMapping
    @Operation(summary = "List projects owned by the authenticated user")
    public ResponseEntity<List<ProjectDto>> listProjects(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(projectService.listUserProjects(principal.getId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a project and its files")
    public ResponseEntity<ProjectDto> getProject(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(projectService.getProject(principal.getId(), id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update project metadata")
    public ResponseEntity<ProjectDto> updateProject(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody ProjectRequest request
    ) {
        return ResponseEntity.ok(projectService.updateProject(principal.getId(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a project and all its files")
    public ResponseEntity<Void> deleteProject(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id
    ) {
        projectService.deleteProject(principal.getId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/files")
    @Operation(summary = "Create a file in a project")
    public ResponseEntity<ProjectFileDto> addFile(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @Valid @RequestBody ProjectFileRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectService.addFile(principal.getId(), id, request));
    }

    @PutMapping("/{id}/files/{fileId}")
    @Operation(summary = "Update a file in a project")
    public ResponseEntity<ProjectFileDto> updateFile(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @PathVariable UUID fileId,
            @Valid @RequestBody ProjectFileRequest request
    ) {
        return ResponseEntity.ok(projectService.updateFile(principal.getId(), id, fileId, request));
    }

    @DeleteMapping("/{id}/files/{fileId}")
    @Operation(summary = "Delete a file from a project")
    public ResponseEntity<Void> deleteFile(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID id,
            @PathVariable UUID fileId
    ) {
        projectService.deleteFile(principal.getId(), id, fileId);
        return ResponseEntity.noContent().build();
    }
}
