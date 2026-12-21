# Product specification

The product contract for fzmark. Implementation decisions belong in [Architecture](architecture.md).

[Documentation index](README.md) · [Project README](../README.md)

## Vision

fzmark is a terminal-native, local-first bookmark explorer for developers and power users. It prioritizes retrieval over administration: launch it, type any remembered part of a bookmark, select a result, and open it.

The experience should feel familiar to CF Explorer users: instant filtering, a compact catalog, slash commands and completion, keyboard shortcuts, contextual pages, clear status feedback, and minimal startup friction.

A user may save dozens or hundreds of different URLs pointing to **the same host**, as well as URLs across many different hosts. URLs may contain deeply nested paths, long unbroken strings, query parameters, fragments, or no path whatsoever. fzmark is deliberately domain-agnostic: a URL is a URL, irrespective of the site, platform, or meaning of its components. No service-specific handling, URL templates, path conventions, or domain-specific assumptions are part of the product.

### Product principles

1. **Search first, manage second.** No folders or registration process before the catalog is usable.
2. **One bookmark, one row.** Hundreds of characters in a path or dozens of tags must not increase row height.
3. **Display abbreviations never change data.** Search, clipboard, persistence, and opening always use the complete URL and tags.
4. **Local first and human editable.** No hosted service, account, external database, or required network on startup.
5. **Keyboard first.** Familiar CF Explorer interactions and consistent behavior on Windows, macOS, and Linux.
6. **Composable.** TUI, non-interactive CLI, and external JSON editing use one authoritative store.
7. **Fail safely.** Never lose bookmarks because of malformed JSON, interrupted writes, conflicting edits, or display truncation.
8. **Treat all URLs uniformly.** Use ordinary URI parsing only for basic validation and extracting the hostname. Search, sort, store, copy, open, and render URLs using generic rules; no host-specific or path-specific interpretation.

### Non-goals for the first release

Browser extension, browser-history indexing, remote synchronization service, web crawling, URL health monitoring, account authentication, folder trees, and a general-purpose search framework. No Spring Boot, SQLite, REST API, or DI framework is needed for the initial local application.

## Core user journeys

| Journey | Interaction |
| --- | --- |
| Find and open a bookmark | Run `fzmark`, type terms, use Up/Down, press Enter |
| Inspect a long URL | Select its row, invoke `/info` or Ctrl+L; scroll the complete URL and all tags |
| Copy a destination | `/copy` or Ctrl+Y copies the original URL, not display text |
| Register a bookmark | `/add`, paste full URL, optionally enter name and tags, save |
| Register from a script | `fzmark add "https://example.com/path" --tag work` |
| Update a bookmark | `/edit` or Ctrl+E; edit the URL, name, and tags |
| Delete a bookmark | `/delete`; explicit confirmation defaults to No |
| Bulk-edit the store | `/json` opens the active JSON file in VS Code by default |
| Reload manual changes | `/refresh` or Ctrl+R; keep the search and selection where possible |

First launch creates an empty valid store if the configured file does not exist, with a helpful prompt to add a bookmark or edit JSON. An existing malformed file must never be interpreted as an empty store.

## Related tools and design references

- [fzf](https://github.com/junegunn/fzf) — benchmark interaction, fuzzy matching, highlighting and preview design. A minimal jq + fzf script could solve a subset of this problem; fzmark adds structured editing, portability, and cohesive command-driven UX.
- [buku](https://github.com/jarun/buku) — command-line bookmarks and tagging; useful functional reference, with a different persistence approach.
- [linkding](https://github.com/sissbruecker/linkding) — self-hosted web-based bookmark management; tagging ideas, not the preferred deployment model.
- [pet](https://github.com/knqyf263/pet) — terminal snippet retrieval; analogous fast personal-information lookup.
- [CF Explorer README](https://github.com/garodriguezlp/cf-explorer/blob/main/README.md), [pom.xml](https://github.com/garodriguezlp/cf-explorer/blob/main/pom.xml), [AGENTS.md](https://github.com/garodriguezlp/cf-explorer/blob/main/AGENTS.md) — primary UX and implementation references.

These comparisons are design pointers, not an exhaustive or freshly benchmarked market review.

## Product decisions

| Decision | Proposed direction |
| --- | --- |
| Product name | **fzmark** (repository and CLI) |
| Primary experience | CF Explorer-inspired, keyboard-first TUI |
| Data | Human-editable local JSON, one record per complete URL |
| Host model | Derived hostname; unlimited independent paths on the same server |
| Long URLs | Full original data; generic width-aware middle ellipsis and match highlighting only |
| Search | Uniform fuzzy matching across the complete URL, optional name and each tag; no service-specific logic |
| Sorting | Hostname by default; also complete URL, name, all tags, and relevance |
| Registration | TUI, CLI, direct JSON editing |
| External editor | `code` on PATH; configurable executable and argument array |
| Distribution | Java 17+, TamboUI/JLine, picocli/Jackson, JBang + Maven |
| Scope | Local-first; no server/database/network dependency |

Outstanding design questions are tracked in the [roadmap](roadmap.md). This is an intended product, not yet a functioning executable.
