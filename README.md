# fzmark

Keyboard-first, local-first fuzzy bookmark finder for the terminal.

- Search complete URLs, bookmark names and tags.
- Sort by hostname (default), URL, name, tags or relevance.
- Open, copy, add and edit links; data lives in `~/.fzmark/bookmarks.json`.

**Status:** design complete enough to begin implementation; no executable yet.

## Quick start (planned)

Requires Java 17+ and [JBang](https://www.jbang.dev/).

```bash
jbang fzmark@garodriguezlp/fzmark
jbang app install fzmark@garodriguezlp/fzmark
fzmark
```

These commands will work after implementation and repository-access setup.

## Usage (planned)

| Key / command | Action |
| --- | --- |
| Type; ↑ / ↓ | Find and select |
| Enter / Ctrl+O | Open |
| Ctrl+Y / Ctrl+L | Copy / details |
| Ctrl+N / Ctrl+E | Add / edit |
| `/json` | Open JSON in VS Code (configurable) |
| `/` | Commands |

## Documentation

[Product spec, UX, storage, search, architecture, development and roadmap](docs/README.md) · [Contributor guardrails](AGENTS.md)
