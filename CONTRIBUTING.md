# Contributing

Contributions are welcome! Here are some ideas:

- Support for other databases (PostgreSQL, MySQL, SQL Server)
- Persistent approval queue (database-backed)
- Authentication for the approval UI
- Docker / docker-compose setup
- Additional MCP tools (e.g. explain query plan, compare schema versions)
- Tests

## How to contribute

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/my-feature`)
3. Commit your changes
4. Open a Pull Request

## Local setup

See [README.md](README.md) for full setup instructions.

## Code style

- Java 17, Spring Boot 3.x
- Lombok for boilerplate reduction
- No direct Oracle modifications — read-only queries only
- All MCP tools must go through the approval queue for data access
