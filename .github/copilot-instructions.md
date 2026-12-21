# Copilot Instructions for fzmark

Follow [AGENTS.md](../AGENTS.md). When reviewing changes, focus on:

- JBang and Maven alignment: new sources listed in `//SOURCES`, dependencies identical in
  `//DEPS` and `pom.xml`.
- Dependency rule: domain and application never import adapters or frameworks.
- Render-thread safety: UI state changes only on the render thread; blocking work on a worker.
- Privacy: no bookmark URLs, tokens or raw bookmark data in logs, diagnostics or error text.
- Exact URL identity: rendering (abbreviation, highlighting, wrapping) never alters values used
  for matching, sorting, clipboard or browser launch.

Skip minor style nits that do not affect readability or maintainability.
