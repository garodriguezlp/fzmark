package fzmark.adapter.cli;

import fzmark.application.BookmarkService;
import fzmark.application.LoadResult;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.ParentCommand;

@Command(name = "validate",
    description = "Check the bookmark JSON; exits non-zero and names the offending entry.")
final class ValidateCommand implements Callable<Integer> {
  @ParentCommand RootCommand root;

  @Override
  public Integer call() throws Exception {
    BookmarkService service = root.environment().bookmarks();
    LoadResult loaded = service.load();
    if (loaded instanceof LoadResult.Failed failed) {
      return Messages.error(root, failed.message() + " (" + service.storeLocation() + ")");
    }
    var catalog = ((LoadResult.Loaded) loaded).catalog();
    String message = "Valid: " + catalog.size() + " bookmark" + (catalog.size() == 1 ? "" : "s")
        + " in " + service.storeLocation();
    root.commandLine().getOut().println(message);
    catalog.readOnlyReason().ifPresent(reason ->
        root.commandLine().getErr().println("Warning: " + reason));
    return ExitCodes.OK;
  }
}
