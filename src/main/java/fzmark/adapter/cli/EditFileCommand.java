package fzmark.adapter.cli;

import fzmark.application.ActionResult;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.ParentCommand;

@Command(name = "edit-file",
    description = "Open the bookmark JSON in the configured editor (default: code).")
final class EditFileCommand implements Callable<Integer> {
  @ParentCommand RootCommand root;

  @Override
  public Integer call() throws Exception {
    ActionResult result = root.environment().bookmarks().editStore();
    if (!result.succeeded()) {
      return Messages.error(root, result.message());
    }
    root.commandLine().getOut().println(result.message());
    return ExitCodes.OK;
  }
}
