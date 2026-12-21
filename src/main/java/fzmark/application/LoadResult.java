package fzmark.application;

import fzmark.application.port.StoreException;

/** Outcome of reading the store. */
public sealed interface LoadResult {
  record Loaded(Catalog catalog) implements LoadResult {}

  record Failed(StoreException.Kind kind, String message) implements LoadResult {}
}
