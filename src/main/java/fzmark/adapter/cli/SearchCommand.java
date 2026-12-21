package fzmark.adapter.cli;

import fzmark.domain.search.SortMode;
import java.util.List;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

@Command(name = "search",
    description = "Search URLs, names and tags; every term must occur contiguously in one.")
final class SearchCommand implements Callable<Integer> {
  @ParentCommand RootCommand root;

  @Parameters(arity = "1..*", paramLabel = "TERM", description = "Query terms.")
  List<String> terms;

  @Option(names = "--sort", converter = SortModeConverter.class,
      completionCandidates = SortModeConverter.class, defaultValue = "host",
      description = "Order: ${COMPLETION-CANDIDATES}. Default: ${DEFAULT-VALUE}.")
  SortMode sort;

  @Option(names = "--json", description = "Print a JSON array.")
  boolean json;

  @Override
  public Integer call() throws Exception {
    return Listing.print(root, String.join(" ", terms), sort, json);
  }
}
