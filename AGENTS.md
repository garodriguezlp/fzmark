# AGENTS.md

Mandatory guidance for contributors and coding agents working on fzmark. Read [Architecture](docs/architecture.md), [Development](docs/development.md), and the relevant specification before making changes.

## Product invariants

- One bookmark per exact, complete URL; any number of URLs per host. Name and tags are optional.
- Never add site-, server-, or path-specific semantics. Use uniform fuzzy matching on the complete URL, name, and each tag. Host is the default sort; URL, name, tags and relevance are supported.
- UI abbreviation, highlighting and wrapping never modify domain values, matching/sort inputs, persistent data, clipboard or browser destinations.
- Local-first, editable JSON; no server or database. Preserve files on malformed input, failed persistence and conflicts.

## Architecture rules

- Apply the dependency rule: `domain` depends on no application/adapters/frameworks; `application` depends on domain and inner-owned outbound ports; adapters depend inward. Composition root wires concrete implementations.
- Keep TamboUI/JLine confined to TUI; picocli to CLI/bootstrap; Jackson and NIO persistence details to the storage adapter; OS launch/clipboard/editor APIs to platform adapters.
- No direct dependency between adapters. Use a narrow callback/port wired at bootstrap if CLI needs to launch TUI.
- Let the TUI and CLI share the same use cases and validation. Never duplicate business rules in presentation. Domain search must not know terminal layout.
- Use package-level architecture tests to enforce the dependency direction and prevent cycles; document and justify any intentional deviation.
- Keep page state render-thread confined. Blocking I/O and platform effects use worker + render dispatch. Discard stale read results, keep selection stable, and never report a committed mutation as canceled.

## Clean code and SOLID

- Small classes with cohesive responsibilities; short, intention-revealing methods at a single level of abstraction. Separate what operation is being performed from low-level steps.
- Prefer immutable records/collections, meaningful types, explicit dependencies, guard clauses, and clear failure results. Avoid global state and incidental mutation.
- SRP: split by reason to change (e.g. model, search, persistence, layout, commands, OS actions), not arbitrary class size.
- OCP: composition and local changes instead of special-case branches or inheritance hierarchies.
- LSP: real and test substitutes honor port contracts consistently, including failure/conflict semantics.
- ISP/DIP: narrow, inner-owned interfaces for actual external effects; do not add an interface for every class.
- Keep complexity proportional: no DI framework, ORM, event bus, multi-module architecture, generic explorer framework or speculative abstraction without a demonstrated need. Avoid god classes, utility dumping grounds, cyclic packages, and duplicated policy.
- Do not impose mechanical method/class line limits; review readability, cohesion and abstraction level instead.

## JBang and Maven parity (non-negotiable)

- Java 17+, full conventional single-module Maven project; JBang is the end-user distribution.
- Same entry point and production source tree for Maven and JBang; no duplicate implementations.
- All JBang directives live in `src/main/java/fzmark/Fzmark.java`. When adding a production source, include it in the alphabetically maintained `//SOURCES` list. When changing required runtime dependencies, update both pom.xml and matching `//DEPS` versions. Maven-only tooling/test dependencies stay test/build scoped.
- Do not assume Maven resources are available to JBang; declare necessary `//FILES` and test launch parity.
- Maintain JBang catalog alias `fzmark` and cross-platform wrappers. See [Development](docs/development.md).
- Once the build scaffold exists, `mvn verify` is the gate (unit, integration, architectural boundaries, dependency/source alignment and launch tests). Use `mvn test` for fast iterations.

## Testing and safety

- Test policies with pure unit tests; use-case tests with fake effect ports; storage integration tests with temp stores; TUI state, input and width-aware render tests; real OS smoke checks for launchers.
- Do not depend on live corporate infrastructure, personal bookmarks or browser state in tests. Synthetic fixtures only.
- Keep exact URL identity; no silent canonicalization, overwrite or lossy clipping. Protect local files; validate before mutation; maintain backups/conflict detection.
- Never interpolate URLs or file paths into unescaped shell commands. Opening/copying/editor launching are explicit user actions. Never log sensitive URLs/tokens, raw bookmark data, or write diagnostic stdout/stderr over a running TUI.
- Test long/unbroken URLs, hidden tag matches, same-host destinations, punctuation, Unicode, terminal widths and Windows argument/clipboard/editor behavior.

## Documentation

- **README.md must remain concise**: purpose, prerequisites, run/install, essential commands, default data location, current project status and docs links. User-facing quick start only; no design essays.
- Detailed product/UX, search, schema, architecture, development, decisions, roadmap and acceptance tests belong under `docs/`. Start at [docs/README.md](docs/README.md).
- Keep docs synchronized with behavior. Link to the authoritative detail rather than duplicating it. Clearly distinguish planned functionality from verified functionality.
- Review the relevant existing docs and code before changing design. Do not mark an item complete without implementation and verification.
