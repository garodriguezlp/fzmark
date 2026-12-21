package fzmark.adapter.cli;

import fzmark.domain.search.SortMode;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;

@Command(name = "list", description = "Print every bookmark (url<TAB>name<TAB>tags, or --json).")
final class ListCommand implements Callable<Integer> {
  @ParentCommand RootCommand root;

  @Option(names = "--sort", converter = SortModeConverter.class,
      completionCandidates = SortModeConverter.class, defaultValue = "host",
      description = "Order: ${COMPLETION-CANDIDATES}. Default: ${DEFAULT-VALUE}.")
  SortMode sort;

  @Option(names = "--json", description = "Print a JSON array.")
  boolean json;

  @Override
  public Integer call() throws Exception {
    return Listing.print(root, "", sort, json);
  }
}
