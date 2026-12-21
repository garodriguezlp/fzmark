package fzmark.adapter.cli;

import fzmark.application.ActionResult;
import fzmark.application.LoadResult;
import fzmark.domain.search.SearchResult;
import fzmark.domain.search.SortMode;
import java.util.List;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

@Command(name = "open", description = "Open the single bookmark matching the query. Several "
    + "matches start the filtered catalog on a terminal; it never opens an arbitrary first match.")
final class OpenCommand implements Callable<Integer> {
  @ParentCommand RootCommand root;

  @Parameters(arity = "1..*", paramLabel = "TERM", description = "Query terms.")
  List<String> terms;

  @Override
  public Integer call() throws Exception {
    CliEnvironment environment = root.environment();
    LoadResult loaded = environment.bookmarks().load();
    if (loaded instanceof LoadResult.Failed failed) {
      return Messages.error(root, failed.message());
    }
    String query = String.join(" ", terms);
    List<SearchResult> matches = ((LoadResult.Loaded) loaded).catalog()
        .search(query, SortMode.RELEVANCE);
    if (matches.isEmpty()) {
      return Messages.error(root, "No bookmark matches the query.");
    }
    if (matches.size() > 1) {
      if (environment.interactive()) {
        return environment.launchTui(query);
      }
      Messages.error(root, matches.size() + " bookmarks match. Refine the query, use "
          + "'fzmark search' to inspect them, or run 'fzmark open' in a terminal to choose.");
      return ExitCodes.NOT_UNIQUE;
    }
    ActionResult result = environment.bookmarks().open(matches.get(0).bookmark());
    if (!result.succeeded()) {
      return Messages.error(root, result.message());
    }
    return ExitCodes.OK;
  }
}
