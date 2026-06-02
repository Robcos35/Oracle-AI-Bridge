# oracle-ai-bridge

> A Spring Boot bridge that lets AI assistants (Claude, Codex) safely explore an Oracle database schema and request query execution — with mandatory human approval before any data is returned.

[![Java](https://img.shields.io/badge/Java-17-blue)](https://adoptium.net/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-brightgreen)](https://spring.io/projects/spring-boot)
[![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0.8-green)](https://spring.io/projects/spring-ai)
[![MCP](https://img.shields.io/badge/MCP-compatible-purple)](https://modelcontextprotocol.io/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

---

## Why

AI coding assistants are powerful — but giving them direct database access is risky. You want them to understand your schema and help you write queries, without ever touching real data unsupervised.

`oracle-ai-bridge` solves this by acting as a controlled gateway:

- The AI can freely **explore schema metadata** (tables, columns, indexes, constraints) — no approval needed.
- The AI can **propose a query** and explain why it needs it — but it goes into a queue.
- A **human reviews and approves** the query from a web UI before anything runs.
- The AI gets the result only after approval and execution.

Nothing runs without a human in the loop.

---

## Architecture

```
┌─────────────────────┐        MCP (SSE)        ┌──────────────────────────┐
│  Claude / Codex     │ ◄─────────────────────► │   oracle-ai-bridge       │
│  (AI assistant)     │                          │   Spring Boot :8088      │
└─────────────────────┘                          │                          │
                                                 │  ┌──────────────────┐   │
┌─────────────────────┐    HTTP /ui/operations   │  │ Approval Queue   │   │
│  Human reviewer     │ ◄─────────────────────► │  │ (in-memory)      │   │
│  (browser)          │                          │  └──────────────────┘   │
└─────────────────────┘                          │                          │
                                                 │  ┌──────────────────┐   │
                                                 │  │ Oracle JDBC      │   │
                                                 │  │ (read-only)      │   │
                                                 │  └──────────────────┘   │
                                                 └──────────┬───────────────┘
                                                            │ JDBC (read-only)
                                                            ▼
                                                 ┌──────────────────────┐
                                                 │   Oracle Database    │
                                                 └──────────────────────┘
```

### Data modes

| Mode | Description | Approval required |
|---|---|---|
| `SCHEMA_ONLY` | Metadata only (tables, columns, indexes, constraints) | No |
| `DATI_MOCK` | Real schema, synthetic anonymized data | Yes |
| `DATI_REALI` | Real data | Yes |

### MCP tools exposed

**Schema exploration (no approval needed):**
- `search_tables(keyword)` — find tables/views by name
- `describe_table(tableName)` — full description with columns, indexes, constraints
- `get_table_columns(tableName)`
- `get_table_indexes(tableName)`
- `get_table_constraints(tableName)`
- `find_column(columnName)` — find a column across all accessible tables
- `find_tables_with_columns(columns)` — find tables that contain all specified columns

**Approval-gated query requests:**
- `request_query_execution(sql, dataMode, maxRows, description)` — proposes a query; never executes directly
- `get_operation_status(operationId)` — check approval status
- `get_operation_result(operationId)` — retrieve result after execution

---

## Prerequisites

- **Java 17+** (`java -version`)
- **Node.js 16+** (`node --version`) — for the MCP stdio bridge
- **Maven Wrapper** — included (`mvnw.cmd` on Windows)
- **Oracle Database** — any version supported by ojdbc11
- **Claude Desktop** and/or **Codex Desktop** — for AI integration

---

## Quick start

### 1. Clone

```bash
git clone https://github.com/YOUR_USERNAME/oracle-ai-bridge.git
cd oracle-ai-bridge
```

### 2. Configure Oracle credentials

Copy the template and fill in your details:

```bash
cp config/oracle-connections.json.template config/oracle-connections.json
```

Edit `config/oracle-connections.json`:

```json
{
  "activeConnection": "mydb",
  "connections": {
    "mydb": {
      "url": "jdbc:oracle:thin:@//YOUR_HOST:1521/YOUR_SERVICE",
      "username": "YOUR_USERNAME",
      "password": "YOUR_PASSWORD"
    }
  }
}
```

> ⚠️ `config/oracle-connections.json` is in `.gitignore` — it will never be committed.

Alternatively, use environment variables:

```powershell
# PowerShell
$env:ORACLE_URL      = "jdbc:oracle:thin:@//YOUR_HOST:1521/YOUR_SERVICE"
$env:ORACLE_USERNAME = "YOUR_USERNAME"
$env:ORACLE_PASSWORD = "YOUR_PASSWORD"
```

```bash
# bash
export ORACLE_URL="jdbc:oracle:thin:@//YOUR_HOST:1521/YOUR_SERVICE"
export ORACLE_USERNAME="YOUR_USERNAME"
export ORACLE_PASSWORD="YOUR_PASSWORD"
```

### 3. Start the bridge

**Windows (PowerShell):**
```powershell
.\start.ps1
```

**Linux/macOS:**
```bash
export ORACLE_URL="..."
export ORACLE_USERNAME="..."
export ORACLE_PASSWORD="..."
./mvnw spring-boot:run
```

The bridge starts on **http://localhost:8088**.

### 4. Verify

```bash
# Health
curl http://localhost:8088/api/health

# Oracle connection
curl http://localhost:8088/api/connection/test
```

### 5. Open the approval UI

```
http://localhost:8088/ui/operations
```

---

## Connect to Claude Desktop

Add to `%APPDATA%\Claude\claude_desktop_config.json` (Windows) or `~/Library/Application Support/Claude/claude_desktop_config.json` (macOS):

```json
{
  "mcpServers": {
    "oracle-ai-bridge": {
      "command": "npx",
      "args": ["-y", "mcp-remote", "http://localhost:8088/sse"]
    }
  }
}
```

Restart Claude Desktop. The bridge must be running before opening a conversation.

---

## Connect to Codex Desktop

Add to `~/.codex/config.toml`:

```toml
[mcp_servers.oracle-ai-bridge]
command = "npx"
args = ["-y", "mcp-remote", "http://localhost:8088/sse"]
startup_timeout_sec = 30
```

Restart Codex Desktop.

---

## Typical workflow

```
1. AI calls search_tables("invoice") → sees table list, no approval needed
2. AI calls describe_table("INVOICES") → sees columns and indexes
3. AI calls request_query_execution(
       sql = "SELECT id, amount, date FROM invoices WHERE year = 2024",
       dataMode = "DATI_MOCK",
       description = "Need sample invoice structure for the report"
   )
   → returns: { operationId: "abc-123", status: "PENDING", riskLevel: "MEDIUM" }

4. Human opens http://localhost:8088/ui/operations
   → reviews the SQL, approves or modifies it, clicks Execute

5. AI calls get_operation_result("abc-123")
   → receives anonymized result (DATI_MOCK) or real data (DATI_REALI)
```

---

## Useful prompts for the AI

```
Explore the schema and find tables related to invoices.
Use only schema_only tools — do not request any data.

Check whether the table ORDERS contains columns YEAR, STATUS and AMOUNT.

Request a DATI_MOCK query to understand the shape of the result.
Wait for human approval before accessing any data.

If you need real data, create a DATI_REALI request and wait for approval.
Do not attempt any workaround.
```

---

## Security constraints

- The AI **never executes queries directly** — all data access goes through the approval queue.
- **DDL and DML are blocked** at both static analysis and runtime.
- **Multiple statements** (`;` separated) are blocked.
- **Query timeout** and **row limit** are enforced on every execution.
- **Passwords are never logged** anywhere.
- **SQL is stored as hash + 120-char preview** in the audit log — never in full.
- **CORS is disabled** by default.
- **Actuator** exposes only `health` and `info`, with no sensitive details.

---

## Configuration reference

Key properties in `src/main/resources/application.yml`:

```yaml
oracle-ai-bridge:
  query:
    default-max-rows: 100      # default row limit per query
    hard-max-rows: 1000        # absolute maximum

  data:
    default-mode: schema_only  # safest default
    sensitive-columns:         # columns always masked in DATI_MOCK
      - COD_FIS
      - NOMINATIVO
      - EMAIL
      - TELEFONO

  audit:
    enabled: true
    file-path: ./logs/audit.jsonl

  web:
    cors:
      allowed-origins: []      # empty = CORS disabled
```

---

## Audit log

Every lifecycle event is appended to `./logs/audit.jsonl` as a JSON line:

```json
{
  "timestamp": "2025-01-15T10:30:00Z",
  "eventType": "OPERATION_EXECUTED",
  "operationId": "abc-123",
  "requester": "mcp",
  "decidedBy": "admin",
  "riskLevel": "MEDIUM",
  "status": "EXECUTED",
  "sqlHash": "sha256:3a7f...",
  "sqlPreview": "SELECT id, amount FROM invoices WHERE year = 2024",
  "rowCount": 42,
  "executionMillis": 187
}
```

---

## Troubleshooting

**DataSource not configured**
→ Check your `config/oracle-connections.json` or env vars. Run `start.ps1` which reads the JSON automatically.

**MCP tools not visible in Claude/Codex**
→ Ensure the bridge is running on port 8088 before starting the AI client.
→ Verify the SSE endpoint: `curl http://localhost:8088/sse`

**ORA-00942: table or view does not exist**
→ Your Oracle user may not have SELECT privilege on `ALL_*` dictionary views. Ask your DBA.

**Operation stays PENDING**
→ Expected behavior. Approve it from `http://localhost:8088/ui/operations`.

---

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md).

---

## License

[MIT](LICENSE)
