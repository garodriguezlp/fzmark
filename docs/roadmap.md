# Implementation roadmap

Incremental deliverables and testable acceptance criteria. No items are marked complete until implemented and verified.

[Documentation index](README.md) · [Project README](../README.md)

## Delivery slices

Each slice should leave the project compiling, keep the previous tests green, and update the authoritative documentation. Start small and integrate early; avoid building elaborate infrastructure before the essential workflow is working.

| Slice | Goal | Exit criteria |
| --- | --- | --- |
| 0. Project foundation | Full single-module Maven project + JBang entry, wrappers, catalog, basic quality gates | Both launch modes display the same help/version; source/dependency alignment and architecture checks run |
| 1. Domain and search | Immutable bookmark, exact URL key, uniform fuzzy matcher, deterministic sort modes | Pure tests pass for many URLs per host, long strings, all tags and sort ties |
| 2. Storage + thin CLI | JSON port/adapter, versioned schema, safe mutations, minimal CLI for add/list/search/validate | CLI round-trips synthetic bookmarks via temp store in both Maven and JBang |
| 3. TUI catalog | Adapt CF shell, searchable catalog, width-aware single-line rows, selection, details and open/copy | User can rediscover and inspect full links; responsive typed search; same use cases as CLI |
| 4. Registration and external editing | Add/edit/delete drafts, configurable code editor, refresh and conflict handling | User can create/update/remove, open JSON, edit and safely reload |
| 5. Launch readiness | Platform smoke tests, documentation, efficiency and error-handling polish | mvn verify; verified JBang + Maven launch; high-value flows tested |

These slices are proposed milestones, not claims about implemented code. Keep them as reviewable changes; split a slice if needed based on its responsibilities.

## Acceptance criteria

Use JUnit 5. Unit test pure search and projection separately from storage, launcher, CLI, and TUI. Add terminal snapshots or render-buffer assertions at defined widths and diverse synthetic data, with no dependency on any real service or corporate endpoint.

| Area | Essential acceptance criteria |
| --- | --- |
| Same host | Save 100+ distinct URLs on one host; all remain separately visible, searchable, editable and openable |
| Long URLs | Round-trip synthetic 2,000+ character URLs, deeply nested paths, arbitrary unbroken strings, percent escapes, queries and fragments without loss or interpretation |
| Similar URLs | Distinguish URLs differing by one character anywhere, by case, path, query, fragment, scheme or port; preserve exact stored values |
| Rendering | Every row is one line at 50, 80, 120+ columns; preserves useful suffix; width measured in cells; no crash on narrow resize |
| Details and paste | Full URL wraps/scrolls; URL input accepts long paste and allows cursor edits; no inserted newlines or unintentional trimming beyond outer whitespace |
| Tags | Zero/one/many tags, hidden tag matches, duplicate normalization, wrapped details, autocomplete |
| Search | Same case-insensitive fuzzy matching across full URL, entire name, and every tag, including invisible content; all-term AND; no host-specific logic or fixed field preference |
| Sort | Host (default), full URL, name, complete tag collections, relevance; deterministic ties, unnamed/untagged records, full hidden fields, identical results in TUI/CLI |
| Selection | Maintain selection across sort/filter/reload when result still exists; no wrong target after edits/deletes |
| Data store | Missing file initialization, malformed and unknown schema failures, preservation of unknown fields or rejection, UTF-8, duplicate check, atomic replacement strategy, validated backup recovery, interrupted write, stale drafts and concurrent writers |
| Platform actions | Browser and clipboard receive exact original URL; test shell metacharacters, spaces, Unicode; editor defaults to code, overrides apply, active path passed intact |
| TUI | Routing / commands vs literal slash/paste, shortcuts and form focus, confirmation, cancel/discard, terminal restoration, no stale async result |
| CLI | Same validation/persistence as TUI; JSON output, nonzero errors, ambiguous open handling |
| Packaging | Maven/JBang dependency alignment, local alias, script and jar launch; Windows/Unix/manual smoke checks, private repo distribution caveat |

The MVP is complete when a user can paste any supported long web URL, assign an optional name and tags, rediscover it by any remembered part of its URL, name or tags, choose their sort mode, inspect/copy/open the exact original, externally edit JSON through VS Code, reload it, and retain all independent URLs on the same host.

## Detailed backlog

### Foundation, domain and persistence

- [ ] Initialize Maven and JBang project and development conventions.
- [ ] Implement URL validator, bookmark model, conservative identity, and versioned Jackson store.
- [ ] Implement safe writes, backup, conflict detection, and validation tests.
- [ ] Build diverse synthetic fixtures with many URLs on the same and different hosts, arbitrary long strings and lengthy metadata.

### Main experience

- [ ] Implement one uniform fuzzy matcher for complete URL/name/tags and all deterministic sorting modes, with host order as default.
- [ ] Adapt CF Explorer shell/navigation/commands to bookmarks.
- [ ] Build single-line catalog, width-aware middle ellipsis, match highlighting and selected preview.
- [ ] Build complete detail page and full-URL browser/clipboard operations.
- [ ] Verify long-path, many-tag, same-host and narrow-terminal UX.

### Registration and editor

- [ ] Add/edit/delete forms, explicit save, tag suggestions and safe confirmations.
- [ ] Implement `/json` and configurable `code` editor launcher.
- [ ] Implement reload preserving filter/selection and conflict reporting.
- [ ] Provide core non-interactive CLI commands with structured output.
- [ ] Test Windows, macOS, Linux and JBang/Maven execution.

These backlog groups complement the delivery slices above. The first usable release must deliver the integrated workflow, not disconnected components.

### Later, based on use

- Browser bookmark import/export.
- Structured filters and tag autocomplete refinement.
- Debounced file watching and optional user-controlled multiple stores.
- Explicit, opt-in page-title retrieval to suggest a bookmark name (never required).
- Optional recent/frequent-use ranking or pinned bookmarks without changing default host sorting.
- Optional MCP tool exposure to register/search bookmarks, using the same application service.
- Revisit extracting reusable explorer-shell components after both CF Explorer and fzmark have demonstrated shared requirements; avoid premature generic framework creation.

## Open design questions

Final width breakpoints and preview height, generic fuzzy scoring details and whether an existing Java matcher meets them, terminal-editor support, private-repo distribution, file watching policy, and whether to support additional URI schemes in future. Test before deciding whether to extract a shared explorer framework.
