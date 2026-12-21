package fzmark.adapter.storage;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Reads the optional {@code config.json} user settings. Unknown settings are ignored. */
public final class SettingsFile {
  /** Editor settings as written by the user; absent values fall back to lower precedence. */
  public record EditorSettings(Optional<String> command, Optional<List<String>> args,
      boolean terminal) {
    public static final EditorSettings NONE =
        new EditorSettings(Optional.empty(), Optional.empty(), false);
  }

  /** Thrown when the settings file exists but cannot be used. */
  public static final class InvalidSettingsException extends Exception {
    InvalidSettingsException(String message) {
      super(message);
    }
  }

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private SettingsFile() {}

  public static EditorSettings readEditor(Path file) throws InvalidSettingsException {
    String json;
    try {
      json = Files.readString(file, StandardCharsets.UTF_8);
    } catch (NoSuchFileException ex) {
      return EditorSettings.NONE;
    } catch (IOException ex) {
      throw new InvalidSettingsException("Could not read " + file + ".");
    }
    JsonNode root;
    try {
      root = MAPPER.readTree(json);
    } catch (JsonProcessingException ex) {
      throw new InvalidSettingsException(file + " is not valid JSON.");
    }
    JsonNode editor = root == null ? null : root.get("editor");
    if (editor == null || editor.isNull()) {
      return EditorSettings.NONE;
    }
    if (!editor.isObject()) {
      throw new InvalidSettingsException("\"editor\" in " + file + " must be an object.");
    }
    Optional<String> command = Optional.empty();
    JsonNode commandNode = editor.get("command");
    if (commandNode != null && !commandNode.isNull()) {
      if (!commandNode.isTextual() || commandNode.asText().isBlank()) {
        throw new InvalidSettingsException("\"editor.command\" in " + file
            + " must be a non-empty string.");
      }
      command = Optional.of(commandNode.asText());
    }
    Optional<List<String>> args = Optional.empty();
    JsonNode argsNode = editor.get("args");
    if (argsNode != null && !argsNode.isNull()) {
      if (!argsNode.isArray()) {
        throw new InvalidSettingsException("\"editor.args\" in " + file
            + " must be an array of strings.");
      }
      List<String> values = new ArrayList<>();
      for (JsonNode arg : argsNode) {
        if (!arg.isTextual()) {
          throw new InvalidSettingsException("\"editor.args\" in " + file
              + " must be an array of strings.");
        }
        values.add(arg.asText());
      }
      args = Optional.of(List.copyOf(values));
    }
    JsonNode terminal = editor.get("terminal");
    if (terminal != null && !terminal.isNull() && !terminal.isBoolean()) {
      throw new InvalidSettingsException("\"editor.terminal\" in " + file + " must be a boolean.");
    }
    return new EditorSettings(command, args, terminal != null && terminal.asBoolean(false));
  }
}
