#!/usr/bin/env python3
"""
Lossless PostgreSQL -> MySQL 8.4 LTS data migration utility for CodeAnywhere.

Exports rows from PostgreSQL via `docker exec ... psql` as UTF-8 JSON lines (UTC
microsecond timestamps), transforms UUID strings to BINARY(16) via UNHEX(...) and
text content via UTF-8 UNHEX(...) to preserve newlines/quotes/backslashes safely,
imports idempotently inside a single MySQL transaction, and verifies row counts and
foreign-key integrity. Never modifies or deletes the source PostgreSQL database.
"""

import argparse
import json
import os
import subprocess
import sys
import uuid


PG_QUERIES = {
    "users": """
        SELECT json_build_object(
            'id', id::text,
            'username', username,
            'email', email,
            'password_hash', password_hash,
            'created_at', to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.US'),
            'updated_at', to_char(updated_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.US')
        )::text FROM users ORDER BY created_at ASC;
    """,
    "projects": """
        SELECT json_build_object(
            'id', id::text,
            'name', name,
            'description', description,
            'owner_id', owner_id::text,
            'created_at', to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.US'),
            'updated_at', to_char(updated_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.US')
        )::text FROM projects ORDER BY created_at ASC;
    """,
    "project_files": """
        SELECT json_build_object(
            'id', id::text,
            'project_id', project_id::text,
            'file_name', file_name,
            'file_path', file_path,
            'content', content,
            'created_at', to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.US'),
            'updated_at', to_char(updated_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI:SS.US')
        )::text FROM project_files ORDER BY created_at ASC;
    """,
}


def run_cmd(cmd, env=None, input_text=None):
    merged_env = os.environ.copy()
    if env:
        merged_env.update(env)
    proc = subprocess.run(
        cmd,
        input=input_text,
        text=True,
        encoding="utf-8",
        capture_output=True,
        env=merged_env,
    )
    if proc.returncode != 0:
        raise RuntimeError(f"Command failed ({' '.join(cmd)}): {proc.stderr.strip()}")
    return proc.stdout


def sql_uuid(uuid_str):
    parsed = uuid.UUID(str(uuid_str).strip())
    return f"UNHEX('{parsed.hex}')"


def sql_utf8(value):
    if value is None:
        return "NULL"
    hex_bytes = str(value).encode("utf-8").hex()
    return f"CONVERT(UNHEX('{hex_bytes}') USING utf8mb4)" if hex_bytes else "''"


def sql_dt(dt_str):
    text = str(dt_str).strip()
    if len(text) < 19:
        raise ValueError(f"Invalid UTC timestamp value: {dt_str!r}")
    return "'" + text.replace("'", "''") + "'"


def export_pg_rows(pg_container, pg_user, pg_db):
    exported = {}
    for table, query in PG_QUERIES.items():
        out = run_cmd([
            "docker", "exec", pg_container,
            "psql", "-U", pg_user, "-d", pg_db, "-t", "-A", "-c", query
        ])
        rows = [json.loads(line) for line in out.splitlines() if line.strip()]
        exported[table] = rows
    return exported


def build_mysql_script(exported):
    lines = [
        "SET NAMES utf8mb4;",
        "SET time_zone = '+00:00';",
        "START TRANSACTION;",
    ]
    for r in exported["users"]:
        lines.append(
            "INSERT INTO users (id, username, email, password_hash, created_at, updated_at) "
            f"VALUES ({sql_uuid(r['id'])}, {sql_utf8(r['username'])}, {sql_utf8(r['email'])}, "
            f"{sql_utf8(r['password_hash'])}, {sql_dt(r['created_at'])}, {sql_dt(r['updated_at'])}) "
            "ON DUPLICATE KEY UPDATE username=VALUES(username), updated_at=VALUES(updated_at);"
        )
    for r in exported["projects"]:
        lines.append(
            "INSERT INTO projects (id, name, description, owner_id, created_at, updated_at) "
            f"VALUES ({sql_uuid(r['id'])}, {sql_utf8(r['name'])}, {sql_utf8(r['description'])}, "
            f"{sql_uuid(r['owner_id'])}, {sql_dt(r['created_at'])}, {sql_dt(r['updated_at'])}) "
            "ON DUPLICATE KEY UPDATE name=VALUES(name), description=VALUES(description), updated_at=VALUES(updated_at);"
        )
    for r in exported["project_files"]:
        lines.append(
            "INSERT INTO project_files (id, project_id, file_name, file_path, content, created_at, updated_at) "
            f"VALUES ({sql_uuid(r['id'])}, {sql_uuid(r['project_id'])}, {sql_utf8(r['file_name'])}, "
            f"{sql_utf8(r['file_path'])}, {sql_utf8(r['content'])}, {sql_dt(r['created_at'])}, {sql_dt(r['updated_at'])}) "
            "ON DUPLICATE KEY UPDATE file_name=VALUES(file_name), content=VALUES(content), updated_at=VALUES(updated_at);"
        )
    lines.append("COMMIT;")
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description="Migrate CodeAnywhere data from PostgreSQL container to MySQL 8.4 container")
    parser.add_argument("--pg-container", default="codeanywhere-postgres-prod")
    parser.add_argument("--pg-user", default="codeanywhere")
    parser.add_argument("--pg-db", default="codeanywhere")
    parser.add_argument("--mysql-container", default="codeanywhere-mysql-prod")
    parser.add_argument("--mysql-user", default="root")
    parser.add_argument("--mysql-db", default="codeanywhere")
    parser.add_argument("--export-json", help="Optional path to keep a transformed JSON backup artifact")
    args = parser.parse_args()

    mysql_pass = os.environ.get("MYSQL_ROOT_PASSWORD") or os.environ.get("MYSQL_PASSWORD")
    if not mysql_pass:
        print("Error: set MYSQL_ROOT_PASSWORD or MYSQL_PASSWORD in environment.", file=sys.stderr)
        sys.exit(1)

    exported = export_pg_rows(args.pg_container, args.pg_user, args.pg_db)
    print(
        f"Exported from PostgreSQL: users={len(exported['users'])}, "
        f"projects={len(exported['projects'])}, project_files={len(exported['project_files'])}"
    )

    if args.export_json:
        with open(args.export_json, "w", encoding="utf-8") as f:
            json.dump(exported, f, indent=2, ensure_ascii=False)

    sql_script = build_mysql_script(exported)
    run_cmd([
        "docker", "exec", "-i", "-e", f"MYSQL_PWD={mysql_pass}",
        args.mysql_container, "mysql", "-u", args.mysql_user,
        "--default-character-set=utf8mb4", args.mysql_db
    ], input_text=sql_script)

    verify_sql = (
        "SELECT "
        "(SELECT COUNT(*) FROM users), "
        "(SELECT COUNT(*) FROM projects), "
        "(SELECT COUNT(*) FROM project_files), "
        "(SELECT COUNT(*) FROM projects p LEFT JOIN users u ON p.owner_id=u.id WHERE u.id IS NULL), "
        "(SELECT COUNT(*) FROM project_files f LEFT JOIN projects p ON f.project_id=p.id WHERE p.id IS NULL);"
    )
    counts_raw = run_cmd([
        "docker", "exec", "-e", f"MYSQL_PWD={mysql_pass}",
        args.mysql_container, "mysql", "-N", "-B", "-u", args.mysql_user,
        "--default-character-set=utf8mb4", args.mysql_db, "-e", verify_sql
    ]).strip()
    u_c, p_c, f_c, orphan_p, orphan_f = [int(x) for x in counts_raw.split("\t")]
    print(f"Verified in MySQL: users={u_c}, projects={p_c}, project_files={f_c}, orphan_projects={orphan_p}, orphan_files={orphan_f}")
    if (
        u_c < len(exported["users"])
        or p_c < len(exported["projects"])
        or f_c < len(exported["project_files"])
        or orphan_p != 0
        or orphan_f != 0
    ):
        print("Migration verification failed!", file=sys.stderr)
        sys.exit(2)
    print("Migration verification PASSED.")


if __name__ == "__main__":
    main()
