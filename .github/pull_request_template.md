## What and why

<!-- What changes for the user of the API, and why. -->

## Checklist

- [ ] The title follows Conventional Commits (`feat(inventory): ...`)
- [ ] Tests were written first and `./mvnw verify` passes locally
- [ ] Schema change: a new Liquibase changeset, no edit of a merged one, runs on H2 and PostgreSQL
- [ ] New or changed endpoint: secured, validated, documented for OpenAPI
- [ ] No module reaches into another module's internals
