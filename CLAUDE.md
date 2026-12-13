# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

tessera-tools: TODO describe. Seeded from java-seedproject; naming, dependency pins and quality gates follow that seed.

## Build commands

```shell
./mvnw verify -Pdefault                         # build + test + all quality gates
./mvnw -pl <module> test -Dtest=FooTest#bar     # single test method
./mvnw spring-javaformat:apply                  # auto-format before committing
```

## Feedback to the seed

If the seed or its docs were wrong or unclear while building this project, record it in Decisions & Learnings below with the tag **seed-feedback**, and report it to the java-seedproject repo.

## Decisions & Learnings

### Decisions & Learnings (Recent — last 14 days)

### Historic (older than 14 days · see git log for the build-up)
