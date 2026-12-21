# Storage and external editor

The local JSON schema, exact URL identity, persistence guarantees and external-editor integration.

[Documentation index](README.md) · [Project README](../README.md)

## JSON storage model

### Files and path resolution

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

### Human-editable schema (version 1)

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

### Safe persistence and external editing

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

## Open JSON in VS Code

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
