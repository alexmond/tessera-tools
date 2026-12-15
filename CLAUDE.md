# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

tessera-tools: a Java port of cjval 0.10.0. `tessera-tools-common` is the shared check result and `CheckSequence`, which runs validators in order. `tessera-tools-cjval` is Spring-free and checks one CityJSON file (schema via NetworkNT 3.0.9 on Jackson 3.1.8, then the cjval structural checks). `CjValidator.getReport` still returns the cjval 0.10.0 report. `tessera-tools-cjval-cli` runs `CjChecks` then `GeometryChecks`. `tessera-tools-tessera` is the Tessera format 0.3.0 check (a port of the core's `tessera.format.validator`, rules F1 to F7; files pinned from a core commit, see `tessera-tools-tessera/parity/`); `tessera-tools-temporal` holds the `tessera_temporal` extension. `tessera-tools-tessera-cli` runs the format check alone; `tessera-tools-cli` runs every check on a model in one report. `tessera-tools-geojson`, `-geojson-cli`, `-cjseq` and `-sample` are the GeoJSON check, its executable, CityJSONSeq conversion and a sample app. The starter is a thin auto-configuration and does not run the geometry checks. The artifact version is this project's version, not cjval's. Naming, dependency pins and quality gates follow java-seedproject.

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
