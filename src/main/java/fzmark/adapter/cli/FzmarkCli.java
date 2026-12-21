package fzmark.adapter.cli;

import picocli.CommandLine;

/** Builds the picocli command tree; the composition root supplies the environment factory. */
public final class FzmarkCli {
  private FzmarkCli() {}

  public static CommandLine commandLine(String version, CliEnvironment.Factory factory) {
    CommandLine commandLine = new CommandLine(new RootCommand(factory));
    commandLine.getCommandSpec().version("fzmark " + version);
    commandLine.setExecutionExceptionHandler((ex, cmd, parseResult) -> {
      if (ex instanceof CliEnvironment.ConfigurationException) {
        cmd.getErr().println("Error: " + ex.getMessage());
        return ExitCodes.FAILURE;
      }
      throw ex;
    });
    commandLine.setExitCodeExceptionMapper(ex -> ExitCodes.USAGE);
    return commandLine;
  }
}
