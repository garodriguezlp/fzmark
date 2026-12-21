package fzmark.adapter.cli;

import fzmark.application.BookmarkDraft;
import fzmark.application.BookmarkService;
import fzmark.application.LoadResult;
import fzmark.application.MutationResult;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

@Command(name = "add", description = "Save a bookmark. Quote URLs containing & ? # or spaces.")
final class AddCommand implements Callable<Integer> {
  @ParentCommand RootCommand root;

  @Parameters(index = "0", paramLabel = "URL", description = "Complete http(s) URL.")
  String url;

  @Option(names = "--name", description = "Optional human-friendly name.")
  String name;

  @Option(names = "--tag", paramLabel = "TAG", description = "Tag. Repeatable.")
  List<String> tags = new ArrayList<>();

  @Override
  public Integer call() throws Exception {
    BookmarkService service = root.environment().bookmarks();
    LoadResult loaded = service.load();
    if (loaded instanceof LoadResult.Failed failed) {
      return Messages.error(root, failed.message());
    }
    var catalog = ((LoadResult.Loaded) loaded).catalog();
    MutationResult result = service.add(catalog, new BookmarkDraft(url, name, tags));
    if (result instanceof MutationResult.Saved saved) {
      root.commandLine().getOut().println("Added " + saved.bookmark().url());
      return ExitCodes.OK;
    }
    if (result instanceof MutationResult.Duplicate) {
      Messages.error(root, "A bookmark with this exact URL already exists.");
      return ExitCodes.NOT_UNIQUE;
    }
    return Messages.mutationFailure(root, result);
  }
}
