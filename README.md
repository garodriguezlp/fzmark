# fzmark

**A keyboard-first fuzzy bookmark finder for the terminal.**

> Find any link in seconds. Keep your bookmarks in a file you own.

**Status:** product and architecture proposal; implementation has not started.
**Reference project:** [CF Explorer](https://github.com/garodriguezlp/cf-explorer).

## 1. Vision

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

## 2. Core user journeys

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

## 3. Catalog UX

### 3.1 Main layout

A fixed top filter, one-line result list, optional selected-item preview, and a CF Explorer-style command/status bar. The catalog opens with the filter focused.

Illustrative layout; exact terminal styling to be validated in implementation:

```text
 fzmark                                        4/7 bookmarks   Sort: host
 Filter > portal reference

 HOST                  NAME / URL                                             TAGS
 portal.example.com    Architecture    /resources/…/architecture/v1             docs work
>portal.example.com    Architecture    /resources/…/architecture/v2             docs work +3
 portal.example.com    /resources/…/architecture/v2?view=summary                 reference
 portal.example.com    /reference/…/a4f8d19b                                    reference archive

 Selected: Architecture
 https://portal.example.com/resources/teams/engineering/shared/reference/
 architecture/v2
 Tags: docs · work · reference · architecture · learning

 Enter Open  Ctrl+L Info  Ctrl+Y Copy  Ctrl+N Add  / Commands
```

Examples use synthetic URLs only; the same catalog behavior applies to all web destinations. No real bookmarks are included in the repository.

### 3.2 Sorting and host grouping

**Default order: hostname A–Z.** Hostname is a grouping/sorting attribute, not a primary key. Each distinct full URL represents an independent bookmark, even if hundreds of entries share the same host. Repeat the hostname in each selectable row; no host tree.

The `/sort` command offers an explicit choice of order. All sort keys are computed from the original, complete data, never from truncated row text.

| Mode | Primary key | Tie-breakers |
| --- | --- | --- |
| Host (default) | Hostname, case-insensitive | Full URL, name, tags |
| URL | Complete original URL, compared lexicographically as text, including scheme, host, path, query and fragment | Name, tags |
| Name | Complete optional bookmark name, case-insensitive; unnamed bookmarks last | Host, full URL, tags |
| Tags | Complete tag collection, compared lexicographically after sorting individual tag strings case-insensitively; untagged bookmarks last | Host, full URL, name |
| Relevance | Match quality across URL, name and all tags | Host, full URL, name, tags |

Use deterministic generic string comparisons, with the exact original URL as a final identity tie-breaker. No numeric build ordering, segment-specific ordering, or URL path interpretation. Tags need not be stored in sorted order: use a derived sorted tag collection for the comparator so different tag entry orders do not affect sorting. Match/query filtering never changes the active sort mode. With no query and relevance selected, use host order.

Keep the full hostname in details; display an explicit port when space permits. Changing query, sort mode, terminal size, or refreshing should preserve the selected bookmark if it remains visible. Otherwise select the first match (or nearest sensible row after deletion). Show matching count and total; clearly represent empty store, no matches, load failure, and unsaved editor changes.

Expose the same sort modes to CLI list/search via `--sort host|url|name|tags|relevance` (host default).

### 3.3 Long URL rendering: critical requirement

A URL may be hundreds or thousands of characters long. Its length, structure, and number of tags cannot determine the width or height of a catalog row. The UI must work equally well for arbitrary URLs, including application pages, static files, opaque identifiers, and long query strings.

For example, these are independent URLs on the same server:

```text
https://portal.example.com/resources/teams/engineering/shared/reference/architecture/v1
https://portal.example.com/resources/teams/engineering/shared/reference/architecture/v2
https://portal.example.com/resources/teams/engineering/shared/reference/architecture/v2?view=summary
https://portal.example.com/reference/archive/records/a4f8d19b
```

A generic width-aware display might look like:

```text
HOST                  URL (abbreviated)                         TAGS
portal.example.com    /resources/teams/…/architecture/v1        docs work
portal.example.com    /resources/teams/…/architecture/v2        docs work +3
portal.example.com    /resources/…/v2?view=summary              reference
portal.example.com    /reference/…/records/a4f8d19b              reference archive
```

**Rendering rules**

- The original URL remains intact. Store, fuzzy search, sort, copy and open the full original string; abbreviation is a UI projection only.
- Use a generic terminal-cell-aware middle ellipsis (prefix + ellipsis + suffix) for any long displayed string. No custom URL-segment parser, site-specific formatting, or attempt to interpret which path components are semantically important. A long unbroken string is handled the same way as a structured path.
- The hostname can be displayed in its own column to support scanning; avoid repeating the host in the URL column if space is constrained. This is only a display choice, not a modification of data or search inputs. Always show the complete URL in the detail page.
- Measure available space in terminal display cells, not UTF-16 string length. Respect wide Unicode characters, combining marks, resize events and safe clipping.
- Give the name/URL column the remaining flexible width. Allocate bounded width to hostname and tags. Show name and shortened URL where space permits; if one must be hidden, favor discoverability and expose the other in the preview/details.
- Highlight actual matches in visible URL, name and tag text; when a match is hidden by truncation, reveal the generic matching text in the selected preview or indicate hidden matches. Do not invent URL-specific highlighting.
- At narrower widths, reduce/hide the tag column before sacrificing useful identification; below a minimum useful width show a resize hint. Never wrap catalog rows.
- For tags, fit as many complete tags as possible plus `+N` for the remaining count. Prefer matched tags when filtering and include every tag in details.
- When a user moves between similar rows, update the selected preview immediately without network activity.
- Rows that look identical after abbreviation must remain separately selectable by original URL; use full details to disambiguate.

Suggested width policy (tune during implementation, not a rigid contract):

| Available columns | Catalog | Preview |
| --- | --- | --- |
| 120+ | Host, name + abbreviated URL, tags | Compact footer with URL and tags |
| 80–119 | Host, name/URL, limited tags | Compact footer if vertical space permits |
| 50–79 | Host and abbreviated destination, tags move to details | Hidden when space is constrained |
| Under 50 | Minimal single-line list or resize hint | Dedicated detail page always available |

The compact preview may cap the number of visible lines, but the dedicated detail page must not cap the original URL or tags.

### 3.4 Full detail page

```text
 Bookmark details

 Name      Architecture
 Host      portal.example.com
 URL       https://portal.example.com/resources/teams/engineering/shared/
           reference/architecture/v2
 Tags      docs, work, reference, architecture, learning

 Enter / Ctrl+O Open  Ctrl+Y Copy URL  Ctrl+E Edit  Esc Back
```

Wrap the original value at terminal width for display only, including long strings with no convenient separators. The page is vertically scrollable, all tags are visible, and copying/opening always uses the full original value. Wrapping never inserts line breaks into the stored URL or clipboard. The URL field in the editor must support long pastes, Home/End, horizontal scrolling or display-only wrapping, and cursor movement without data loss.

### 3.5 Keyboard and commands

Follow CF Explorer's lowercase, single-word command registry with availability predicates, prefix suggestions, Tab completion, contextual help, and mnemonic shortcuts.

| Slash command | Shortcut | Behavior |
| --- | --- | --- |
| `/open` | Enter (catalog/details), Ctrl+O | Open selected URL in default browser |
| `/add` | Ctrl+N | Open registration form |
| `/edit` | Ctrl+E | Edit selected bookmark |
| `/info` | Ctrl+L | Open full detail page |
| `/copy` | Ctrl+Y | Copy original URL |
| `/delete` | — | Confirm and delete selected bookmark |
| `/refresh` | Ctrl+R | Reload JSON |
| `/json` | — | Open the active JSON store in configured editor |
| `/sort` | — | Select host, URL, name, tags, or relevance order |
| `/back` | Ctrl+B / Esc | Return to previous page |
| `/quit` | Ctrl+X / Ctrl+C | Exit safely |

Enter must only open a link when the catalog or detail page owns the key, not while editing a field or choosing a command. Esc closes the command palette, returns from a detail page, or clears a root filter; a dirty editor asks before discarding.

**Slash collision:** URLs contain slashes. A typed slash in empty catalog input starts command mode, while slashes inside a nonempty filter and all slashes in URL fields are literal. Provide a deliberate escape for leading literal slash (e.g. type two slashes to enter a literal leading slash), and keep pasted URLs literal even if the clipboard starts with a slash. F2 can open the command palette independently when the filter already contains text. Document and test this interaction.

CF Explorer explicitly reserves Ctrl+A/C/D/F/H/I/J/M/Q/S/V/W/Z because terminals or operating systems intercept or alias them. Preserve this restriction for registered shortcuts. In particular use **F2 to save the editor form** (context-specific) rather than relying on Ctrl+S; Tab/Shift+Tab traverse form fields. Respect paste, AltGr, Kitty/non-Latin keyboard decoding, bracketed paste, and terminal restoration.

## 4. Registration and management

A bookmark requires only a URL. Name and tags are optional and can be added later. No metadata-fetching request is required.

### 4.1 TUI editor

```text
 Add bookmark

 URL *   https://portal.example.com/resources/teams/engineering/shared/reference/architecture/v2|
 Name    Architecture
 Tags    docs, work, reference, architecture, learning

 Suggested tags: reference · research · work

 Tab Next  Shift+Tab Previous  F2 Save  Esc Cancel
```

- Paste the complete original URL; keep the viewport scrolled to its cursor and make the full text inspectable.
- Provide a field for optional name and tag entry, with existing tag suggestions. Tags may be entered as chips/tokens or comma-separated with a clear parsing contract. For V1 commas separate tags; trim whitespace; spaces inside a tag are allowed. JSON stores tags as an array.
- Support any number of tags in the model, wrapping/scrolling the tag editor when needed.
- Normalize duplicate tags case-insensitively, preserving a consistent display spelling. Do not force a predefined tag registry.
- Suggest known tags from current catalog data. Use explicit completion without taking over normal focus traversal.
- Validate URL on save using standard URI parsing; accept supported absolute HTTP/HTTPS web URLs, with host, optional port, path, query, and fragment. Local development links (localhost, IP addresses, internal hostnames) are valid. Reject embedded user-info credentials and control characters. Do not apply service-specific or domain-specific rules.
- Exact duplicates are not silently inserted; indicate existing bookmark and offer to edit it.
- For edits, retain the original key until successful save and reject collision with another bookmark.
- Persist immediately after explicit save; show success only after the disk commit succeeds. Cancel discards the draft.

### 4.2 CLI entry points

Proposed command structure (picocli):

```bash
fzmark
fzmark add 'https://portal.example.com/resources/teams/engineering/shared/reference/architecture/v2' \
  --name 'Architecture' --tag docs --tag work --tag reference

fzmark list
fzmark list --sort url
fzmark search 'portal reference'
fzmark search 'architecture v2' --sort relevance --json
fzmark open 'architecture v2'
fzmark edit-file
fzmark validate
fzmark --file /path/to/bookmarks.json
```

Use the normal quoting syntax of the caller's shell for URLs containing query delimiters or shell metacharacters.

- `fzmark` without a subcommand starts the TUI.
- `add` accepts repeatable `--tag` options and optional `--name`. The same service and validator as TUI add are used.
- `search` and `list` are useful without a TTY; concise text or structured JSON output. No ANSI/control sequences in machine-readable output. Support the same sort modes as the TUI (host, url, name, tags, relevance).
- `open` with one unambiguous match opens it; several matches launch the filtered selector on a TTY, or fail with actionable guidance when operating non-interactively. Never open an arbitrary first match.
- `edit-file` mirrors `/json`.
- `validate` returns nonzero for parse/validation errors; identifies offending entry/field without dumping sensitive URLs.
- Errors go to stderr for CLI commands only; conventional exit codes; do not corrupt JSON stdout.
- Optional `--exit-on-open` closes the TUI after a successful open; default keeps it running.

A future `fzmark import` / export may support browser bookmark HTML and other managers. Do not automatically import all private browser data.

## 5. JSON storage model

### 5.1 Files and path resolution

For continuity with CF Explorer, prefer a straightforward home-directory convention over hiding the primary data file inside platform-specific directories:

```text
~/.fzmark/
├── bookmarks.json
├── bookmarks.json.bak   # previous validated version, when available
├── bookmarks.json.lock  # stable lock file for cooperating fzmark writers
└── config.json          # optional settings (not bookmark content)
```

Resolve against Java `System.getProperty("user.home")` and use Path APIs, never assume Unix slash handling.

| OS | Default bookmarks file |
| --- | --- |
| Linux | `$HOME/.fzmark/bookmarks.json` |
| macOS | `$HOME/.fzmark/bookmarks.json` |
| Windows | `%USERPROFILE%\.fzmark\bookmarks.json` (normally corresponds to Java user.home) |

This is deliberately a cross-platform developer-tool convention, not a claim of native OS defaults. Linux XDG data, macOS Application Support and Windows LocalAppData are valid alternatives via an override.

**Store precedence:** explicit `--file` > `FZMARK_FILE` > default home path. Resolve to an absolute normalized path for display and filesystem operations. An explicitly configured store always has its own adjacent lock/backup; avoid writing backups into the default home store by mistake.

No Git tracking of the user's runtime data by default. User-managed sync/backups are possible but not built into V1. Treat internal hostnames and query strings as potentially confidential.

### 5.2 Human-editable schema (version 1)

```json
{
  "version": 1,
  "bookmarks": [
    {
      "url": "https://portal.example.com/resources/teams/engineering/shared/reference/architecture/v1",
      "name": "Architecture",
      "tags": ["docs", "work", "reference"]
    },
    {
      "url": "https://portal.example.com/resources/teams/engineering/shared/reference/architecture/v2",
      "name": "Architecture",
      "tags": ["docs", "work", "reference", "architecture", "learning"]
    },
    {
      "url": "https://portal.example.com/resources/teams/engineering/shared/reference/architecture/v2?view=summary",
      "tags": ["reference", "summary"]
    },
    {
      "url": "https://portal.example.com/reference/archive/records/a4f8d19b",
      "tags": ["reference", "archive"]
    },
    {
      "url": "https://docs.spring.io/spring-boot/",
      "name": "Spring Boot reference",
      "tags": ["java", "spring", "documentation"]
    },
    {
      "url": "https://github.com"
    }
  ]
}
```

| Field | Type | Required | Rules |
| --- | --- | --- | --- |
| `version` | integer | Yes | Schema version; reject unsupported versions without rewriting |
| `bookmarks` | array | Yes | Independent bookmark records; flat collection |
| `url` | string | Yes | Absolute HTTP/HTTPS URI, preserved after trimming accidental surrounding input whitespace |
| `name` | string | No | Human-friendly optional bookmark name (also called title) |
| `tags` | string array | No | Omitted means empty; no arbitrary tag-count limit |

Provide an empty initial document `{"version":1,"bookmarks":[]}` and pretty-print UTF-8 JSON with a final newline. No host, path, or display fields are stored; derive only strictly necessary display/sort metadata using standard URI parsing. No UUID, timestamps, folders, or description are required initially.

**Identity:** use the full original stored URL as the exact unique key. Keep all distinct strings as distinct bookmarks; never infer that two different destinations are equivalent. No URL canonicalization, path decoding, reordering query parameters, stripping fragments, redirects, default port coercion, or domain-specific normalization. Case-insensitive search and sorting are derived projections only and never alter identity. Use the exact URL key to track selection and detect duplicate records. URI parsing and validation should not perform DNS or HTTP requests. Distinct links on the same hostname may share a name or tags and remain independent.

Do not silently drop unsupported fields on rewrite; either preserve them or reject clearly before any mutation. Version forward-compatibility and future migrations must not destroy the original data.

### 5.3 Safe persistence and external editing

Store responsibility: load complete snapshot, validate all records, write complete valid snapshot using Jackson, and return explicit result/error.

1. Acquire a stable sidecar file lock for fzmark writers.
2. Read current bytes and validate prior to mutation. Detect changed content since the user's draft/snapshot with a digest; refuse stale/conflicting updates instead of overwriting.
3. Serialize a candidate to a uniquely named temporary file **in the same directory**, validate it, flush/force it when supported.
4. Preserve the previous validated bytes as backup, with protection appropriate to the original file.
5. Replace primary file atomically where supported. If atomic replacement is not available, use a conservative tested strategy or fail safely; never claim universal crash-proof atomicity.
6. Release lock, then publish the new snapshot/status to UI. Clean abandoned temporary files only if clearly safe.

A sibling lock coordinates fzmark instances; a manual editor need not honor it. Compare the current content immediately before replacing and report any detected external change; do not promise absolute race prevention against noncooperating processes. Reload before editing when a change is known; never write while an invalid external draft is on disk.

A failed refresh preserves the last valid in-memory catalog (with prominent stale/error status and mutation disabled until valid reload), does not destroy the user's edited file or automatically restore backups over it. On startup with invalid data, expose the file/editor and refresh, not an empty writable catalog.

Optional file watching is a later enhancement: debounce and handle editor rename/create event patterns; suspend automatic reread conflict resolution while a form is dirty. V1 uses explicit reload and change detection at mutation time.

## 6. Open JSON in VS Code

**`/json` (open JSON)** and `fzmark edit-file` launch the active resolved bookmark file in a configurable external editor. Visual Studio Code is the default: run **`code` from PATH** with the absolute file path as an argument.

Conceptual invocation:

```bash
code /absolute/path/to/bookmarks.json
```

Do not assume VS Code is installed, install it, or silently substitute another program. Show an actionable error if the executable cannot be resolved: add VS Code's `code` launcher to PATH or configure another executable.

Optional settings in `~/.fzmark/config.json`:

```json
{
  "editor": {
    "command": "code",
    "args": []
  }
}
```

Examples:

```json
{"editor":{"command":"code","args":["--reuse-window"]}}
```

```json
{"editor":{"command":"nvim","args":[]}}
```

| Setting | Precedence |
| --- | --- |
| Executable | `--editor` > `FZMARK_EDITOR` > config editor.command > `code` |
| Argument list | repeatable `--editor-arg` > config editor.args > empty list |

Use argument arrays with the file path appended as one argument, not a concatenated shell command. Resolve PATH and explicit absolute paths. For Windows, support VS Code's PATH shim safely: test resolution to the actual executable or a carefully implemented trusted script-launch adapter; do not interpolate file paths into arbitrary shell commands. Spaces, Unicode, ampersands and shell metacharacters in paths must work safely. Test the actual launch on Windows, not only simulated os.name.

Launch GUI editors asynchronously; default does not use `--wait`. Show file path and refresh hint after launch. For a configured terminal editor (e.g. nvim), provide a supported foreground/suspended-TUI mode that restores terminal state after editor exit, or give an explicit limitation until that mode is implemented. Re-read on return from a foreground editor; background editor sessions use refresh.

For a missing store, initialize a valid document before invoking the editor. For existing malformed JSON, open the existing bytes without rewriting them. Never invoke an editor automatically during startup.

## 7. Fuzzy search

### 7.1 Uniform matching across all bookmark data

A minimal in-memory engine is appropriate for a personal catalog. Separate matching, scoring, sorting, and rendering so semantics can evolve without altering disk format.

The three searchable fields are the **complete original URL, the complete optional bookmark name, and every individual tag** (including hidden tags). They are all first-class searchable inputs. Since the hostname is within the URL, it is naturally searchable without any special knowledge of the site.

Match all of the URL as ordinary text: scheme, hostname, port, path, query keys and values, fragment, percent escapes, and any other legal URL characters. No URL-specific search logic, decoding, normalization beyond generic case folding, service-specific rules, path structure, or special weighting of path components. Apply the same fuzzy matching algorithm to each field.

Every nonempty whitespace-delimited query term must match at least one searchable field; terms may match different fields for the same bookmark (AND across terms, OR across URL/name/individual tags). Search case-insensitively using a stable locale normalization. Do not require a query prefix or field designation. Match each term within a field or individual tag rather than accidentally bridging unrelated metadata. Keep original positions for highlighting.

A fuzzy term matches consecutive or ordered nonconsecutive characters. Prefer exact matches, prefixes, contiguous substrings and compact subsequences, and penalize excessive gaps using identical criteria regardless of field.

| Query | Illustrative intent |
| --- | --- |
| `portal` / `prtl` | Host within any matching URL, or matching name/tag |
| `architecture` | Any URL, name or tag containing or fuzzy-matching the term |
| `work reference` | Both terms occur somewhere across URL, name or tags |
| `v2 summary` | Match variant in complete URL, even if it is hidden by abbreviation |
| `engineering` | Deep substring of a URL, independent of visibility |
| `a4f8` | Match arbitrary opaque string |
| `?view=summary` | Match literal URL query text |
| `#section` | Match literal fragment text |

Fuzzy subsequence results are not typo correction. Implement an explicitly specified matcher and measure its behavior; avoid calling it identical to fzf unless equivalence is verified. A library/matcher choice should be based on a proof of concept covering long, similar strings and many tags.

### 7.2 Scoring and sorting

- Use the same exact/prefix/substring/compact-subsequence scoring criteria independently for URL, name, and each tag. No fixed field preference or domain-specific scoring. For each query term use the best score among matching fields; aggregate across terms without rewarding a bookmark merely for having more tags or more copies of the same text.
- Avoid spurious long-string scores by penalizing gaps using generic matching rules. Do not exclude a valid match because a URL or tag was truncated in the catalog.
- Return match information (field + positions), not only boolean or score, to support highlight projection.
- Default host sort keeps groups predictable. User can explicitly select host, full URL, name, all tags, or relevance order (see Section 3.2); sorting uses complete original values and the same model in TUI/CLI.
- Empty query shows all bookmarks in the active sort order (host order when relevance is selected).
- Recalculate only when input or snapshot changes, not during every render tick. Cache normalized search fields per snapshot; never precompute clipped rows as search text.
- Target responsive typing for at least several thousand personal bookmarks under normal terminal widths; benchmark synthetic long URLs, arbitrary punctuation and many tags before setting performance claims.

Later consider optional structured filters such as `host:portal`, `tag:work`, quoted phrases, exclusions, and exact matching. Keep free-text fuzzy matching the primary interface.

## 8. Architecture

Use the same broad stack as CF Explorer, but not its Cloud Foundry domain or backend.

```mermaid
flowchart TB
    TUI["TamboUI + JLine<br/>Catalog, editor, details, shell"]
    CLI["picocli<br/>Scriptable commands"]
    S["BookmarkService<br/>Application use cases"]
    M["Bookmark model<br/>Validation + identity"]
    E["BookmarkSearch<br/>Match, score, sort"]
    R["JsonBookmarkStore<br/>Jackson + safe I/O"]
    P["Platform actions<br/>Browser, clipboard, editor"]
    F[("bookmarks.json")]
    TUI --> S
    CLI --> S
    S --> M
    S --> E
    S --> R
    S --> P
    R --> F
```

Design for small cohesive classes and composition. The TUI and CLI call the same application service; one does not implement another's CRUD. No DI framework is necessary. Use immutable domain records/snapshots; mutable page state lives on the UI thread.

Suggested production packages (not a mandate for a class per concept):

```text
fzmark/
├── Fzmark.java                 # picocli/JBang entry point
├── bookmark/
│   ├── Bookmark.java
│   ├── BookmarkKey.java
│   └── BookmarkValidator.java
├── application/
│   └── BookmarkService.java
├── storage/
│   ├── BookmarkStore.java
│   └── JsonBookmarkStore.java
├── search/
│   ├── FuzzyMatcher.java
│   └── BookmarkSearch.java
├── platform/
│   ├── BrowserLauncher.java
│   ├── ClipboardSupport.java
│   └── EditorLauncher.java
├── config/
│   └── FzmarkConfig.java
├── cli/
└── tui/
    ├── shell/
    ├── BookmarkCatalogPage.java
    ├── BookmarkRowLayout.java
    ├── BookmarkDetailsPage.java
    └── BookmarkEditorPage.java
```

The store handles persistence, validation, versions and concurrency; search is pure and testable; the view owns layout and key handling; platform adapters own OS-specific launch/copy behavior.

### 8.1 CF Explorer patterns to reuse

The reference repository's README, pom.xml, AGENTS.md, directory tree, and selected Java classes were inspected. Review the exact source again before transplanting code.

| CF Explorer reference | Reuse/adapt for fzmark |
| --- | --- |
| [ShellCommand](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/model/ShellCommand.java) | Lowercase command keys, availability predicates, reserved shortcuts and validation |
| [ShellState](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/model/ShellState.java), ShellPage | Navigation stack, command suggestions, contextual selection, status, confirmations, cancellable operations |
| [ShellView](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/ui/ShellView.java) | TamboUI shell composition, keyboard decoding, terminal-friendly input; adapt slash rules for URLs and context-specific form key ownership |
| [ApplicationCatalogPage](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/ui/ApplicationCatalogPage.java) | Compact catalog, token filtering/highlights, selection by stable identity and refresh; replace app/status columns with width-aware URL rows and true fuzzy engine |
| ExplorerCommands | Register domain-neutral interaction commands; replace CF operations with bookmark actions |
| [BrowserLauncher](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/browser/BrowserLauncher.java) | Reuse the testable interface pattern; harden Windows behavior for arbitrary URLs instead of blindly copying the existing cmd /c start invocation |
| [ClipboardSupport](https://github.com/garodriguezlp/cf-explorer/blob/main/src/main/java/cf/explorer/io/ClipboardSupport.java) | Testable platform action and feedback; adapt headless/error behavior |
| Activity / LoadingView | Visible feedback without blocking render thread |
| [AGENTS.md](https://github.com/garodriguezlp/cf-explorer/blob/main/AGENTS.md), DependencyAlignmentTest, LaunchIT | JBang-first distribution with Maven parity, render-thread ownership, shortcut checks, launch-path tests |

Do not copy Cloud Foundry clients, authentication, app lifecycle logic, SSH, cache or WireMock fixtures. The bookmark read/write path is local.

**Threading:** follow CF Explorer's model: shell/page state is render-thread confined. Blocking file IO, clipboard, editor and browser actions run through a worker executor and dispatch safe results to the render thread. Use generation/cancellation checks on refresh and async page loads; do not apply stale results to a page the user has left. For writes, distinguish cancel-before-commit from already committed; never claim a write was canceled after it reached disk.

### 8.2 Stack and distribution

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

### 8.3 Browser and clipboard safety

Open only validated HTTP/HTTPS URLs in the OS default browser. Use platform APIs or safe argument-vector process launching, not unescaped shell commands; Windows is especially important for URLs containing `&`, `%`, query strings and fragments. Validate behavior with fake launchers and real OS smoke tests. Report launcher failure and leave selection intact. Do not fetch a URL, scrape metadata, preflight host connections or silently open several links.

Clipboard copies exactly the selected URL, independent of rendering. Handle unavailable clipboard/headless sessions with actionable feedback. Rendering must escape/control terminal control characters rather than treating user-provided data as terminal instructions. Avoid including full URLs, tags, auth data or query parameters in diagnostics; local links can disclose work details. Keep user data private, restrict file permissions where supported, and never log arbitrary command-line content while in TUI.

## 9. Test strategy and acceptance criteria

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

## 10. Implementation roadmap

### Phase 1 — Core model and persistence

- [ ] Initialize Maven and JBang project and development conventions.
- [ ] Implement URL validator, bookmark model, conservative identity, and versioned Jackson store.
- [ ] Implement safe writes, backup, conflict detection, and validation tests.
- [ ] Build diverse synthetic fixtures with many URLs on the same and different hosts, arbitrary long strings and lengthy metadata.

### Phase 2 — Main experience

- [ ] Implement one uniform fuzzy matcher for complete URL/name/tags and all deterministic sorting modes, with host order as default.
- [ ] Adapt CF Explorer shell/navigation/commands to bookmarks.
- [ ] Build single-line catalog, width-aware middle ellipsis, match highlighting and selected preview.
- [ ] Build complete detail page and full-URL browser/clipboard operations.
- [ ] Verify long-path, many-tag, same-host and narrow-terminal UX.

### Phase 3 — Registration and editor

- [ ] Add/edit/delete forms, explicit save, tag suggestions and safe confirmations.
- [ ] Implement `/json` and configurable `code` editor launcher.
- [ ] Implement reload preserving filter/selection and conflict reporting.
- [ ] Provide core non-interactive CLI commands with structured output.
- [ ] Test Windows, macOS, Linux and JBang/Maven execution.

These phases collectively define the proposed first usable release; ship the integrated workflow, not disconnected components.

### Later, based on use

- Browser bookmark import/export.
- Structured filters and tag autocomplete refinement.
- Debounced file watching and optional user-controlled multiple stores.
- Explicit, opt-in page-title retrieval to suggest a bookmark name (never required).
- Optional recent/frequent-use ranking or pinned bookmarks without changing default host sorting.
- Optional MCP tool exposure to register/search bookmarks, using the same application service.
- Revisit extracting reusable explorer-shell components after both CF Explorer and fzmark have demonstrated shared requirements; avoid premature generic framework creation.

## 11. Related tools and design references

- [fzf](https://github.com/junegunn/fzf) — benchmark interaction, fuzzy matching, highlighting and preview design. A minimal jq + fzf script could solve a subset of this problem; fzmark adds structured editing, portability, and cohesive command-driven UX.
- [buku](https://github.com/jarun/buku) — command-line bookmarks and tagging; useful functional reference, with a different persistence approach.
- [linkding](https://github.com/sissbruecker/linkding) — self-hosted web-based bookmark management; tagging ideas, not the preferred deployment model.
- [pet](https://github.com/knqyf263/pet) — terminal snippet retrieval; analogous fast personal-information lookup.
- [CF Explorer README](https://github.com/garodriguezlp/cf-explorer/blob/main/README.md), [pom.xml](https://github.com/garodriguezlp/cf-explorer/blob/main/pom.xml), [AGENTS.md](https://github.com/garodriguezlp/cf-explorer/blob/main/AGENTS.md) — primary UX and implementation references.

These comparisons are design pointers, not an exhaustive or freshly benchmarked market review.

## 12. Decisions and open questions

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

Resolve during implementation: final width breakpoints and preview height, generic fuzzy scoring details and whether an existing Java matcher meets them, terminal-editor support, private-repo distribution, file watching policy, and whether to support additional URI schemes in future. Test before deciding whether to extract a shared explorer framework.

The document describes intended behavior and design decisions. It does not imply an existing executable or validated implementation.
