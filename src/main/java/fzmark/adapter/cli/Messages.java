package fzmark.adapter.cli;

import fzmark.application.MutationResult;

/** Error reporting to stderr; stdout stays reserved for command output. */
final class Messages {
  private Messages() {}

  static int error(RootCommand root, String message) {
    root.commandLine().getErr().println("Error: " + message);
    return ExitCodes.FAILURE;
  }

  static int mutationFailure(RootCommand root, MutationResult result) {
    return error(root, describe(result));
  }

  static String describe(MutationResult result) {
    if (result instanceof MutationResult.Invalid invalid) {
      return invalid.message();
    }
    if (result instanceof MutationResult.Conflict conflict) {
      return conflict.message();
    }
    if (result instanceof MutationResult.Failed failed) {
      return failed.message();
    }
    if (result instanceof MutationResult.NotFound) {
      return "The bookmark no longer exists.";
    }
    if (result instanceof MutationResult.Duplicate) {
      return "A bookmark with this exact URL already exists.";
    }
    throw new IllegalArgumentException("not a failure");
  }
}
