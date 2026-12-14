package com.codeanywhere.repository;

import com.codeanywhere.entity.Project;
import com.codeanywhere.entity.ProjectFile;
import com.codeanywhere.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FlywayJpaRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectFileRepository projectFileRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void persistsAndCascadesUsersProjectsAndFilesUnderFlywaySchema() {
        User user = new User();
        user.setUsername("repo_tester");
        user.setEmail("repo@example.com");
        user.setPasswordHash("$2a$12$examplehashvalueexamplehashvalueexamplehashva");
        User savedUser = userRepository.saveAndFlush(user);

        Project project = new Project();
        project.setName("Demo Workspace");
        project.setDescription("Testing JPA mappings");
        project.setOwner(savedUser);
        Project savedProject = projectRepository.saveAndFlush(project);

        ProjectFile file = new ProjectFile();
        file.setProject(savedProject);
        file.setFileName("Main.java");
        file.setFilePath("src/Main.java");
        file.setContent("class Main {}");
        savedProject.getFiles().add(file);
        ProjectFile savedFile = projectFileRepository.saveAndFlush(file);

        assertThat(projectRepository.findAllByOwnerIdOrderByUpdatedAtDesc(savedUser.getId())).hasSize(1);
        assertThat(projectFileRepository.existsByProjectIdAndFilePath(savedProject.getId(), "src/Main.java")).isTrue();
        assertThat(projectFileRepository.findByIdAndProjectId(savedFile.getId(), savedProject.getId())).isPresent();

        entityManager.clear();

        Project managedProject = projectRepository.findById(savedProject.getId()).orElseThrow();
        projectRepository.delete(managedProject);
        projectRepository.flush();
        entityManager.clear();

        assertThat(projectFileRepository.findById(savedFile.getId())).isEmpty();
    }
}
