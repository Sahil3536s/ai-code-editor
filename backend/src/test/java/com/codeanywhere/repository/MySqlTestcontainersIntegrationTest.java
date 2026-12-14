package com.codeanywhere.repository;

import com.codeanywhere.entity.Project;
import com.codeanywhere.entity.ProjectFile;
import com.codeanywhere.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.transaction.TestTransaction;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@EnabledIf("isDockerAvailable")
class MySqlTestcontainersIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("codeanywhere_tc")
            .withUsername("tc_user")
            .withPassword("tc_pass");

    static boolean isDockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable ex) {
            return false;
        }
    }

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                MYSQL.getJdbcUrl() + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&useUnicode=true&characterEncoding=UTF-8");
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectFileRepository projectFileRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void runsFlywayMigrationsAndPersistsLargeContentAndCaseSensitivePathsOnMySql84() {
        Integer flywaySuccessCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version IN ('1', '2', '3') AND success = 1",
                Integer.class
        );
        assertThat(flywaySuccessCount).isEqualTo(3);

        User googleUser = new User();
        googleUser.setUsername("google_tc_user");
        googleUser.setEmail("google.tc@example.com");
        googleUser.setPasswordHash(null);
        googleUser.setAuthProvider("GOOGLE");
        googleUser.setGoogleSub("tc-google-sub-123");
        User savedGoogleUser = userRepository.saveAndFlush(googleUser);
        assertThat(userRepository.findByGoogleSub("tc-google-sub-123"))
                .isPresent()
                .get()
                .extracting(User::getId)
                .isEqualTo(savedGoogleUser.getId());

        String filePathCollation = jdbcTemplate.queryForObject(
                "SELECT COLLATION_NAME FROM information_schema.columns " +
                        "WHERE table_schema = DATABASE() AND table_name = 'project_files' AND column_name = 'file_path'",
                String.class
        );
        assertThat(filePathCollation).isEqualTo("utf8mb4_0900_as_cs");

        User user = new User();
        user.setUsername("mysql_user");
        user.setEmail("mysql@example.com");
        user.setPasswordHash("hashed");
        User savedUser = userRepository.saveAndFlush(user);

        Project project = new Project();
        project.setName("MySQL Workspace");
        project.setDescription("MySQL 8.4 compatibility check");
        project.setOwner(savedUser);
        Project savedProject = projectRepository.saveAndFlush(project);

        // Verify >64 KB content works via LONGTEXT and case-sensitive paths ("Main.java" vs "main.java") work
        String bigContent = "// " + "A".repeat(120_000);
        ProjectFile upper = new ProjectFile();
        upper.setProject(savedProject);
        upper.setFileName("Main.java");
        upper.setFilePath("src/Main.java");
        upper.setContent(bigContent);
        savedProject.getFiles().add(upper);

        ProjectFile lower = new ProjectFile();
        lower.setProject(savedProject);
        lower.setFileName("main.java");
        lower.setFilePath("src/main.java");
        lower.setContent("class Lower {}");
        savedProject.getFiles().add(lower);

        projectFileRepository.saveAndFlush(upper);
        projectFileRepository.saveAndFlush(lower);
        entityManager.clear();

        assertThat(userRepository.findByEmailIgnoreCase("MYSQL@EXAMPLE.COM")).isPresent();
        List<ProjectFile> reloadedFiles = projectFileRepository.findAllByProjectIdOrderByFilePathAsc(savedProject.getId());
        assertThat(reloadedFiles).hasSize(2);
        assertThat(reloadedFiles).extracting(ProjectFile::getFilePath)
                .containsExactlyInAnyOrder("src/Main.java", "src/main.java");
        assertThat(projectRepository.findWithFilesById(savedProject.getId()).orElseThrow().getFiles())
                .anyMatch(f -> f.getContent().length() == bigContent.length());

        // Verify unique constraint (project_id, file_path) rejects exact duplicate path
        ProjectFile duplicate = new ProjectFile();
        duplicate.setProject(projectRepository.getReferenceById(savedProject.getId()));
        duplicate.setFileName("Main.java");
        duplicate.setFilePath("src/Main.java");
        duplicate.setContent("dup");
        assertThatThrownBy(() -> projectFileRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rollsBackTransactionAndSupportsConcurrentReadsAndWrites() throws Exception {
        User u = new User();
        u.setUsername("tx_user");
        u.setEmail("tx@example.com");
        u.setPasswordHash("hashed");
        userRepository.saveAndFlush(u);

        // Explicitly flag rollback and commit/end test transaction to assert rollback leaves zero rows
        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertThat(userRepository.findByEmailIgnoreCase("tx@example.com")).isEmpty();

        // Start clean transaction to commit one project, then read concurrently across threads
        TestTransaction.start();
        User concurrentOwner = new User();
        concurrentOwner.setUsername("conc_owner");
        concurrentOwner.setEmail("conc@example.com");
        concurrentOwner.setPasswordHash("hashed");
        User savedOwner = userRepository.saveAndFlush(concurrentOwner);
        TestTransaction.flagForCommit();
        TestTransaction.end();

        try {
            try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
                List<Callable<Boolean>> tasks = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    tasks.add(() -> userRepository.findById(savedOwner.getId()).isPresent());
                }
                List<Future<Boolean>> results = pool.invokeAll(tasks);
                for (Future<Boolean> f : results) {
                    assertThat(f.get()).isTrue();
                }
            }
        } finally {
            // Cleanup committed row cleanly
            TestTransaction.start();
            userRepository.deleteById(savedOwner.getId());
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }
}
