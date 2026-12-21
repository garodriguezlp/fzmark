# Development and build

Maven is the development build and JBang is the distribution experience. This document specifies parity, verification and platform constraints.

[Documentation index](README.md) · [Project README](../README.md)

## Stack and distribution

Baseline versions below are those declared in CF Explorer's inspected Maven configuration, not a claim that these are the newest releases:

| Technology | Baseline | Purpose |
| --- | --- | --- |
| Java | 17+ | Runtime |
| TamboUI toolkit | 0.7.0 | Terminal UX/layout/rendering |
| TamboUI JLine3 backend | 0.7.0 | Terminal integration |
| JLine | 3.25.1 | Input and terminal capabilities |
| picocli | 4.7.6 | CLI |
| Jackson databind | 2.19.1 | JSON |
| SLF4J | 2.0.17 | Optional sanitized diagnostics |
| JUnit Jupiter | 5.12.2 | Tests |
| Maven | 3.9+ | Development and verification |
| JBang | wrappers and catalog | End-user distribution |

Start from this compatible baseline and upgrade as appropriate after testing against actual terminal behavior. JBang is the product; Maven is the development build. Use the same production sources and dependency versions in both. One entry point declares JBang directives and sorted source references. Dependency-alignment tests prevent drift. Include Unix and PowerShell wrappers and `jbang-catalog.json` defining alias `fzmark`.

Intended future invocation (once implemented and published/access is configured):

```bash
jbang fzmark@garodriguezlp/fzmark
jbang app install fzmark@garodriguezlp/fzmark
fzmark
```

Use `fzmark` as repository and executable name; no extra alias is required. The current repository is private; remote JBang use will require appropriate repository access or an approved distribution strategy. Do not publish it or configure release automation without a deliberate decision.

## Single source tree: Maven + JBang

```text
fzmark/
├── pom.xml
├── jbang
├── jbang.cmd / jbang.ps1              # appropriate wrapper(s)
├── jbang-catalog.json
├── src/main/java/fzmark/Fzmark.java   # main + JBang directives
├── src/main/java/fzmark/...           # shared production code
├── src/test/java/fzmark/...           # Maven test source tree
├── docs/
├── README.md
└── AGENTS.md
```

- Use a **full, conventional Maven project**: standard Maven directory structure, dependencies declared in pom.xml, normal IDE import, JUnit tests, and Maven packaging. Prefer a single-module project until there is a demonstrated module boundary.
- JBang executes the **same production Java source files**; it is not a parallel implementation, a separate Maven project, or a generated duplicate source tree. No special JBang-only business classes.
- Use one JBang entry point, `src/main/java/fzmark/Fzmark.java`. Keep all JBang directives there: Java version, dependencies, and source references. Include every production Java source exactly once using alphabetically maintained `//SOURCES` relative paths. Each production dependency in the Maven build that JBang execution requires must have the corresponding matching-version `//DEPS` declaration. Test-scope and Maven tooling dependencies are not runtime JBang dependencies.
- Do not assume resources under Maven's `src/main/resources` automatically appear in JBang. If resources are needed, declare them via JBang `//FILES` using a tested path and verify both launch modes.
- Place catalog aliases and wrapper scripts at root. Same application main method, defaults, action semantics and storage locations in both modes.
- Reference CF Explorer's [AGENTS.md](https://github.com/garodriguezlp/cf-explorer/blob/main/AGENTS.md) and `DependencyAlignmentTest` for the established parity discipline.

### Build and test commands (after scaffold is implemented)

```bash
mvn test
mvn verify
./jbang fzmark
mvn exec:java
java -jar target/fzmark.jar
```

Windows smoke check via the bundled PowerShell/cmd wrapper as implemented. The final jar packaging strategy and exec configuration must make the documented commands work. Test JBang from a fresh cache where infrastructure permits; don't claim private remote alias installation before verifying access.

### Required quality gate

`mvn verify` is the release-quality gate. It must include:

1. JUnit unit tests for domain search, validation, exact identity and comparators.
2. Application use-case tests with fake ports (success, invalid input, duplicates, conflict, effect failures).
3. Adapter integration tests using temporary directories and test launchers (never real bookmarks).
4. UI model/key routing/row projection and representative rendering tests.
5. Package dependency architecture test (see [Architecture](architecture.md#6-architecture-checks)).
6. Dependency/source/resource alignment test between pom.xml and JBang declarations; fail if a production source or required dependency is missing or out of sync.
7. Launch parity integration tests (Maven-built runnable jar, Maven exec, local JBang main/alias, and remote catalog-style launch wherever feasible). Use temporary store paths to prove shared behavior.

Use `mvn test` for the fast development loop; integration launch tests may run via failsafe at verify stage. Explicitly test Windows, macOS, and Linux launch capabilities, rather than assuming os.name simulation is equivalent to a real platform smoke test.

## Documentation discipline

- Root README: concise quick start only—what it does, prerequisites, installation/run commands, essential keys, storage location, docs link and accurate project status.
- Details and rationale live under `docs/`. Organize by concern; each document is authoritative for that concern. Link instead of restating.
- Update user-facing behavior, architecture and acceptance criteria in the corresponding document as part of a feature change.
- Keep examples runnable when implementation exists. Clearly label planned commands today. Avoid walls of prose, duplicative release instructions, and feature encyclopedias in root README.
- Never place personal bookmark JSON, internal servers, tokenized URLs, logs or test data from an actual user's store in Git. Use fictional hosts and synthetic fixtures; ignore local build output.

## Browser and clipboard safety

Open only validated HTTP/HTTPS URLs in the OS default browser. Use platform APIs or safe argument-vector process launching, not unescaped shell commands; Windows is especially important for URLs containing `&`, `%`, query strings and fragments. Validate behavior with fake launchers and real OS smoke tests. Report launcher failure and leave selection intact. Do not fetch a URL, scrape metadata, preflight host connections or silently open several links.

Clipboard copies exactly the selected URL, independent of rendering. Handle unavailable clipboard/headless sessions with actionable feedback. Rendering must escape/control terminal control characters rather than treating user-provided data as terminal instructions. Avoid including full URLs, tags, auth data or query parameters in diagnostics; local links can disclose work details. Keep user data private, restrict file permissions where supported, and never log arbitrary command-line content while in TUI.
