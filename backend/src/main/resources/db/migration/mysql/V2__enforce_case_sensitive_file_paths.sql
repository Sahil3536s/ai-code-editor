-- Enforce case-sensitive collation on project_files.file_path for MySQL 8.4+
-- so paths such as src/Main.java and src/main.java stay distinct even on
-- managed MySQL servers using default utf8mb4_0900_ai_ci server collation.
SELECT 1;
/*!80000 ALTER TABLE project_files MODIFY COLUMN file_path VARCHAR(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs NOT NULL */;
