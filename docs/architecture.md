# Architecture

Clean Architecture principles applied pragmatically to a single-process Java terminal application. The product is intentionally small; the boundaries matter more than framework terminology.

[Documentation index](README.md) · [Project README](../README.md)

## 1. Goals

- Keep business decisions independent of terminal, CLI, JSON, disk, and OS mechanisms.
- Share one application model across interactive and non-interactive interfaces.
- Separate abstraction levels: policy says *what* must happen; adapters implement *how*.
- Prefer small, cohesive classes and methods; depend on abstractions at actual boundaries.
- Maintain a single Maven/JBang source tree.
- Avoid premature frameworks, multi-module decomposition, and unnecessary layers.

Clean Architecture is a dependency discipline, not a web architecture. A bookmark finder is an excellent candidate: storage, search, presentation and platform I/O change for different reasons.

## 2. Dependency rule

**Source dependencies point inward.** Outer mechanisms depend on inner policy; the domain never imports an adapter. The application defines contracts for required external effects, and adapters implement those contracts.

```mermaid
flowchart TB
    Boot["Composition root / Fzmark"]
    TUI["TUI adapter (TamboUI + JLine)"]
    CLI["CLI adapter (picocli)"]
    App["Application / use cases + outbound ports"]
    D["Domain / bookmarks, identity, search policy"]
    Store["JSON store adapter (Jackson + NIO)"]
    OS["Platform adapter (browser, clipboard, editor)"]
    Boot --> TUI
    Boot --> CLI
    Boot --> App
    Boot --> Store
    Boot --> OS
    TUI --> App
    CLI --> App
    App --> D
    Store --> App
    OS --> App
    Store --> D
```

Arrows mean **compile-time dependencies**, not runtime call direction. At runtime, the application calls a port; dependency inversion allows the injected adapter to serve it.

| Layer | Owns | Must not depend on |
| --- | --- | --- |
| Domain | Bookmark, identity, validation, fuzzy matching/sorting policy, immutable values | Application, adapters, UI, Jackson, picocli, TamboUI, OS I/O |
| Application | Use-case orchestration, application results, transactions/conflict decisions, outbound ports | Concrete adapters, terminal events/rendering, Jackson, picocli, subprocess/file implementations |
| Adapter: TUI | Shell/navigation, per-page state, input event routing, row projection, rendering | Concrete storage/OS adapters; CLI |
| Adapter: CLI | Argument mapping, subcommands, text/JSON output, exit codes | Concrete storage/OS adapters; TUI internals |
| Adapter: JSON | JSON mapping, versioned snapshots, validation at boundary, lock/atomic writing/backup | TUI, CLI, composition root |
| Adapter: platform | Browser, clipboard, editor launch, OS capability detection | TUI, CLI, concrete persistence |
| Composition root | Config resolution, construction, wiring, lifecycle and application launch | Nothing depends on it |

Adapters may use inner immutable model types. Keep dependency cycles forbidden, including across feature packages. Use the JDK where practical, but no filesystem, network, terminal, clipboard or process side effects in pure domain code. The application defines portable business errors/results; adapter detail exceptions remain behind the boundary.

## 3. Package structure

One Maven project, conventional source directories, feature cohesion inside the identified layers. Names may evolve when justified; these are intended boundaries, not instructions to instantiate dozens of empty classes.

```text
src/main/java/fzmark/
├── Fzmark.java                       # composition root / JBang entry
├── domain/
│   ├── bookmark/
│   │   ├── Bookmark.java
│   │   ├── BookmarkKey.java
│   │   └── BookmarkValidator.java
│   └── search/
│       ├── FuzzyMatcher.java
│       ├── BookmarkSearch.java
│       ├── SearchResult.java
│       └── SortMode.java
├── application/
│   ├── BookmarkService.java           # small use-case entry points
│   └── port/
│       ├── BookmarkStore.java
│       ├── BrowserLauncher.java
│       ├── ClipboardSupport.java
│       └── EditorLauncher.java
├── adapter/
│   ├── storage/
│   │   └── JsonBookmarkStore.java
│   ├── platform/
│   │   ├── SystemBrowserLauncher.java
│   │   ├── SystemClipboardSupport.java
│   │   └── SystemEditorLauncher.java
│   ├── cli/
│   └── tui/
│       ├── shell/
│       ├── catalog/
│       ├── details/
│       └── editor/
└── config/                           # startup-only config resolution

src/test/java/fzmark/                  # mirrors production package boundaries
```

The names above are examples; only introduce a class when it has a cohesive responsibility. The public application API can begin with a small concrete service rather than an interface per use case. Split by use case or responsibility as complexity grows; avoid a giant BookmarkService. Domain search can start with concrete pure classes. The adapter interfaces in `application.port` are purposeful seams for effects, not abstract factories for everything. If the CLI needs to start a filtered TUI, inject a narrow launch callback from the composition root, not direct dependency on TUI internals.

### Domain design

- Prefer immutable records/value objects or small final classes and defensive immutable collections.
- `Bookmark` contains exactly the data semantics defined in [Storage](storage.md): URL, optional name, tags; no JSON annotations or UI-specific state.
- Exact identity is the full stored URL. Hostname is derived via standard URI parsing only for display/sort.
- Search and comparators operate on full domain values. Return match positions separately from render styles; no terminal width in the domain.
- Enforce invariant validity when constructing/mutating bookmarks; user-facing form validation can call the same domain rule. Avoid duplicate validators with divergent behavior.

### Application design

- TUI and CLI call the same use cases for adding, editing, deleting, selecting/searching, validating/reloading and performing explicit platform actions.
- The use case controls the operation and result (success, validation failure, duplicate, conflict, I/O failure); storage adapter owns lock, read/modify/write and atomic implementation. Define a snapshot/revision contract at the port so stale mutations cannot accidentally overwrite data.
- Depend on narrowly shaped ports representing what the application needs. Store interface accepts domain data and revision semantics, not filesystem paths, Jackson nodes or OS error types.
- Application core should be runnable/testable with in-memory fake ports without a terminal, network, disk or subprocess.
- Interactive behavior such as confirmations and unsaved drafts is presentation state. The action must be explicit before mutation; CLI has its own appropriate safe contract, not simulated UI input.

### Presentation design

Separate key routing, page state, row layout, and rendering. A page composes these responsibilities instead of becoming an all-in-one 1,000-line class.

| Component | Responsibility |
| --- | --- |
| Shell / navigation | Command registry, available commands, contextual shortcuts, transitions, statuses |
| Catalog state | Query, sort mode, selection key, scroll and snapshot state |
| Search input handler | Editing, paste, key ownership and dispatch |
| Row projector / layout | Width allocation, generic abbreviation, match highlighting projection |
| Catalog renderer | Convert projected rows to TamboUI elements |
| Detail page | Present full selected bookmark |
| Editor draft / page | Input draft, validation feedback, explicit save/discard |

Only split when there is actual independent behavior; state and a tiny renderer can live together initially. Never persist a projected or abbreviated row, and never search it.

### Infrastructure design

- JSON adapter converts between versioned persistence DTOs and domain objects. Keep Jackson annotations and configuration here; domain remains framework-free. Handle malformed/schema-incompatible files without destruction.
- Platform adapters work with validated complete URL strings and resolved editor paths. They do not know application workflow or page state.
- Keep OS-dependent branches and command resolution narrow and isolated. No domain-specific URL formatting or canonicalization.
- Configuration belongs near startup; use it to construct store/platform adapters. Avoid global mutable config or service locators.

## 4. Execution and state

Retain CF Explorer's render-thread discipline. TUI page state is render-thread confined. Use worker threads for blocking storage and platform effects, and dispatch results to the render thread. Never block the renderer, never update from a worker, and ignore stale asynchronous read results across page changes or reload generations. Writes require a clear commit boundary; do not label a durable write canceled after it reaches disk.

Pure matching and sorting may run synchronously if benchmarked responsive; compute from a snapshot and only when query or data changes. Move heavier work to an explicit cancellable worker only when evidence warrants it.

```mermaid
sequenceDiagram
    actor User
    participant UI as TUI
    participant UC as Add bookmark use case
    participant Port as BookmarkStore port
    participant JSON as JSON adapter
    User->>UI: Save draft
    UI->>UC: Submit complete bookmark + revision
    UC->>UC: Validate domain rules
    UC->>Port: Persist requested mutation
    Port->>JSON: Implement transaction
    JSON-->>Port: Committed snapshot / conflict / error
    Port-->>UC: Result
    UC-->>UI: Application result (render-dispatched)
    UI-->>User: Update catalog or preserve draft with error
```

## 5. Clean code: architectural decision criteria

| Principle | Applied rule |
| --- | --- |
| SRP | One cohesive reason to change. Store serialization, search, layout and launching are separate. |
| OCP | Add a command or adapter locally; do not grow host/scheme-specific branches in search or rendering. Prefer composition over inheritance. |
| LSP | Fake and real ports honor the same contract, including failure/conflict semantics. |
| ISP | Interfaces expose only operations consumers need; avoid broad repositories and god interfaces. |
| DIP | Inner use cases depend on inner-owned ports rather than file/OS/terminal implementations. |
| Single level of abstraction | High-level flows read as use-case intent; move low-level parsing, iteration, file and process details into focused collaborators/methods. |
| Small abstractions | Prefer short named methods with one purpose and small cohesive classes. Refactor when multiple reasons to change emerge; no arbitrary line-count ceremony. |
| Simplicity | No DI framework, generic framework, event bus, ORM, CQRS, plugin architecture or additional build modules unless a demonstrated requirement warrants them. |

Use intention-revealing names, early guard clauses, bounded nesting, explicit failure handling and meaningful types. Avoid incidental mutability, static global state, cross-layer DTO leakage, duplicated policies, generic utility dumping grounds, premature hierarchy and speculative abstractions. Prefer testability through pure functions and injected effects, not mocking implementation details.

## 6. Architecture checks

Build verification must eventually enforce the dependency direction, not just describe it.

- Add an architecture test (e.g. a test-scoped ArchUnit dependency or an equivalent reliable dependency checker) asserting domain imports no outer package/framework, application imports no adapters, cross-adapter dependencies are forbidden, packages are acyclic, and only composition constructs concrete adapters for injection.
- Keep architecture tests at the package/dependency level; avoid brittle tests that restrict class counts or method lengths.
- Verify core use cases using in-memory fake ports and domain tests without a TTY or files.
- For each new capability, identify which layer owns it, preserve contract tests, and ensure Maven/JBang alignment remains green.
- Breaking a boundary requires an explicit documented architecture decision and review rather than a convenience import.

See [Development](development.md) and [Contributor guardrails](../AGENTS.md).

## 7. CF Explorer patterns to reuse

The reference repository's README, pom.xml, AGENTS.md, directory tree, and selected Java classes were inspected. Review the exact source again before transplanting code.

| CF Explorer reference | Reuse/adapt for fzmark |
| --- | --- |
| [ShellCommand](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/model/ShellCommand.java) | Lowercase command keys, availability predicates, reserved shortcuts and validation |
| [ShellState](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/model/ShellState.java), ShellPage | Navigation stack, command suggestions, contextual selection, status, confirmations, cancellable operations |
| [ShellView](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/ui/ShellView.java) | TamboUI shell composition, keyboard decoding, terminal-friendly input; adapt slash rules for URLs and context-specific form key ownership |
| [ApplicationCatalogPage](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/ui/ApplicationCatalogPage.java) | Compact catalog, token filtering/highlights, selection by stable identity and refresh; replace app/status columns with generic width-aware URL rows and uniform fuzzy engine |
| ExplorerCommands | Register domain-neutral interaction commands; replace CF operations with bookmark actions |
| [BrowserLauncher](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/browser/BrowserLauncher.java) | Reuse the testable interface pattern; harden Windows behavior for arbitrary URLs instead of blindly copying the existing cmd /c start invocation |
| [ClipboardSupport](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/io/ClipboardSupport.java) | Testable platform action and feedback; adapt headless/error behavior |
| Activity / LoadingView | Visible feedback without blocking render thread |
| [AGENTS.md](https://github.com/garodriguezlp/cf-explorer/blob/main/AGENTS.md), DependencyAlignmentTest, LaunchIT | JBang-first distribution with Maven parity, render-thread ownership, shortcut checks, launch-path tests |

Do not copy Cloud Foundry clients, authentication, app lifecycle logic, SSH, cache or WireMock fixtures. The bookmark read/write path is local.

Apply these patterns selectively; do not import CF domain dependencies or reproduce unnecessarily large classes. See Section 4 for threading.

## 8. Evolution

Build the second concrete explorer first; extract a shared explorer library only when duplication and change patterns demonstrate a real reusable abstraction. Prefer separate application ownership until those boundaries are proven. Record consequential future decisions in focused `docs/decisions/` notes when needed, not a speculative ADR collection on day one.
