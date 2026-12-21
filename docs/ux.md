# UX specification

User-facing interaction, catalog and commands. See [Search](search.md) and [Storage](storage.md) for behavior below the presentation layer.

[Documentation index](README.md) · [Project README](../README.md)

## Catalog UX

### Main layout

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

 Enter Open+quit  Ctrl+O Open  Ctrl+L Info  Ctrl+Y Copy  Ctrl+N Add  / Commands
```

Examples use synthetic URLs only; the same catalog behavior applies to all web destinations. No real bookmarks are included in the repository.

### Sorting and host grouping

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

### Long URL rendering: critical requirement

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

### Full detail page

```text
 Bookmark details

 Name      Architecture
 Host      portal.example.com
 URL       https://portal.example.com/resources/teams/engineering/shared/
           reference/architecture/v2
 Tags      docs, work, reference, architecture, learning

 Enter Open+quit  Ctrl+O Open  Ctrl+Y Copy URL  Ctrl+E Edit  Esc Back
```

Wrap the original value at terminal width for display only, including long strings with no convenient separators. The page is vertically scrollable, all tags are visible, and copying/opening always uses the full original value. Wrapping never inserts line breaks into the stored URL or clipboard. The URL field in the editor must support long pastes, Home/End, horizontal scrolling or display-only wrapping, and cursor movement without data loss.

### Keyboard and commands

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

## Registration and management

A bookmark requires only a URL. Name and tags are optional and can be added later. No metadata-fetching request is required.

### TUI editor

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

### CLI entry points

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
- In the TUI, Enter opens and exits; `/open` and Ctrl+O open and stay. A failed launch never exits.

A future `fzmark import` / export may support browser bookmark HTML and other managers. Do not automatically import all private browser data.
