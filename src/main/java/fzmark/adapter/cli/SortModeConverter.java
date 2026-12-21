package fzmark.adapter.cli;

import fzmark.domain.search.SortMode;
import java.util.Arrays;
import java.util.Iterator;
import picocli.CommandLine;

/** Parses {@code --sort host|url|name|tags|relevance}. */
final class SortModeConverter implements CommandLine.ITypeConverter<SortMode>, Iterable<String> {
  @Override
  public SortMode convert(String value) {
    return SortMode.fromKey(value).orElseThrow(() -> new CommandLine.TypeConversionException(
        "expected one of host, url, name, tags, relevance"));
  }

  @Override
  public Iterator<String> iterator() {
    return Arrays.stream(SortMode.values()).map(SortMode::key).iterator();
  }
}
