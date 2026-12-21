package fzmark.adapter.tui;

import fzmark.adapter.tui.shell.Shell;
import fzmark.adapter.tui.shell.ShellCommand;
import java.util.List;

/** The slash-command registry: names, mnemonic shortcuts and availability. */
final class BookmarkCommands {
  private BookmarkCommands() {}

  static List<ShellCommand> create(BookmarkController controller, Shell shell) {
    return List.of(
        new ShellCommand("open", 'o', "Open the selected URL in the browser and stay",
            controller::hasSelection, controller::open),
        new ShellCommand("openall", 'g', "Open every bookmark matching the filter and stay",
            controller::canOpenAll, controller::openAll),
        new ShellCommand("add", 'n', "Add a bookmark", controller::canAdd, controller::add),
        new ShellCommand("edit", 'e', "Edit the selected bookmark", controller::canEdit,
            controller::edit),
        new ShellCommand("info", 'l', "Show every detail of the selected bookmark",
            controller::hasSelection, controller::info),
        new ShellCommand("copy", 'y', "Copy the selected URL", controller::hasSelection,
            controller::copy),
        new ShellCommand("delete", ShellCommand.NO_SHORTCUT, "Delete the selected bookmark",
            controller::canEdit, controller::delete),
        new ShellCommand("refresh", 'r', "Reload the bookmark file", controller::notEditing,
            controller::refresh),
        new ShellCommand("json", ShellCommand.NO_SHORTCUT,
            "Open the bookmark file in the configured editor", controller::notEditing,
            controller::json),
        new ShellCommand("sort", ShellCommand.NO_SHORTCUT, "Choose the catalog order",
            controller::canSort, controller::sort),
        new ShellCommand("back", 'b', "Return to the previous page", shell::hasOpenPages,
            shell::back),
        new ShellCommand("quit", 'x', "Exit fzmark", () -> true, shell::requestQuit));
  }
}
