# ssts-integrated-webapp

A Spring Boot + Thymeleaf website for Sandy Springs Tamil School (SSTS):
public pages (home/about/team/calendar/gallery), authenticated dashboards for
admin/staff/volunteers/parents, and a feature-flagged `/superadmin/**` module
space. PostgreSQL backend, deployed via Docker to Render.

## Quickstart

```sh
./gradlew bootRun   # injects DB env vars from .vscode/launch.json; serves http://localhost:8081
./gradlew test
```

## Full documentation -- read `AGENTS.md`

`AGENTS.md` at the repo root is the **single source of truth** for this
project: stack, structure map, conventions, security rules, database
discipline, CI/CD, and gotchas. Read it before changing anything -- it records
decisions and past incidents that are not discoverable from the code.

Dated incident histories and measurement forensics live in
`docs/decisions/`.

The supplied school logo is sourced from the existing public school website.
Public location, schedule, and welcome copy are based on the current site.

