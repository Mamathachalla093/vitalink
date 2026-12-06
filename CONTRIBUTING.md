# Contributing

1. Branch from `main`: `feat/<short-name>` or `fix/<short-name>`.
2. Run `mvn verify` before pushing. It runs unit, architecture (ArchUnit) and Testcontainers integration tests.
3. Use Conventional Commits (`feat:`, `fix:`, `docs:`, `test:`, `refactor:`).
4. Open a PR using the template. CI must be green, and you need one approval (two for clinical rules).
