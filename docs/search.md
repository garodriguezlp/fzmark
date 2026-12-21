# Search specification

Uniform fuzzy retrieval across the complete URL, optional name and every tag; independent of TUI layout or URL structure.

[Documentation index](README.md) · [Project README](../README.md)

## Fuzzy search

### Uniform matching across all bookmark data

A minimal in-memory engine is appropriate for a personal catalog. Separate matching, scoring, sorting, and rendering so semantics can evolve without altering disk format.

The three searchable fields are the **complete original URL, the complete optional bookmark name, and every individual tag** (including hidden tags). They are all first-class searchable inputs. Since the hostname is within the URL, it is naturally searchable without any special knowledge of the site.

Match all of the URL as ordinary text: scheme, hostname, port, path, query keys and values, fragment, percent escapes, and any other legal URL characters. No URL-specific search logic, decoding, normalization beyond generic case folding, service-specific rules, path structure, or special weighting of path components. Apply the same fuzzy matching algorithm to each field.

Every nonempty whitespace-delimited query term must match at least one searchable field; terms may match different fields for the same bookmark (AND across terms, OR across URL/name/individual tags). Search case-insensitively using a stable locale normalization. Do not require a query prefix or field designation. Match each term within a field or individual tag rather than accidentally bridging unrelated metadata. Keep original positions for highlighting.

A term matches only as one contiguous run of characters (case- and accent-insensitive) anywhere in the URL, name or a single tag. Scattered characters never match, so `jen` does not match `Java ... /index.html`. Prefer exact matches, then prefixes, then substrings, favoring word-boundary starts and earlier positions, using identical criteria regardless of field.

| Query | Illustrative intent |
| --- | --- |
| `portal` | Host within any matching URL, or matching name/tag |
| `architecture` | Any URL, name or tag containing or fuzzy-matching the term |
| `work reference` | Both terms occur somewhere across URL, name or tags |
| `v2 summary` | Match variant in complete URL, even if it is hidden by abbreviation |
| `engineering` | Deep substring of a URL, independent of visibility |
| `a4f8` | Match arbitrary opaque string |
| `?view=summary` | Match literal URL query text |
| `#section` | Match literal fragment text |

Matching is deliberately literal: no subsequence matching and no typo correction. Subsequence matching was removed because it produced unexplainable matches (for example `jen` matching unrelated URLs).

### Scoring and sorting

- Use the same exact/prefix/substring scoring criteria independently for URL, name, and each tag. No fixed field preference or domain-specific scoring. For each query term use the best score among matching fields; aggregate across terms without rewarding a bookmark merely for having more tags or more copies of the same text.
- Avoid spurious long-string scores by penalizing late starts using generic matching rules. Do not exclude a valid match because a URL or tag was truncated in the catalog.
- Return match information (field + positions), not only boolean or score, to support highlight projection.
- Default host sort keeps groups predictable. User can explicitly select host, full URL, name, all tags, or relevance order (see [Sorting and host grouping](ux.md#sorting-and-host-grouping)); sorting uses complete original values and the same model in TUI/CLI.
- Empty query shows all bookmarks in the active sort order (host order when relevance is selected).
- Recalculate only when input or snapshot changes, not during every render tick. Cache normalized search fields per snapshot; never precompute clipped rows as search text.
- Target responsive typing for at least several thousand personal bookmarks under normal terminal widths; benchmark synthetic long URLs, arbitrary punctuation and many tags before setting performance claims.

Later consider optional structured filters such as `host:portal`, `tag:work`, quoted phrases, exclusions, and exact matching. Keep free-text fuzzy matching the primary interface.
