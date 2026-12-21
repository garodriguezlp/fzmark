package fzmark.adapter.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsFileTest {
  @TempDir Path dir;

  @Test
  void missingFileMeansDefaults() throws Exception {
    SettingsFile.EditorSettings settings = SettingsFile.readEditor(dir.resolve("config.json"));
    assertEquals(Optional.empty(), settings.command());
    assertFalse(settings.terminal());
  }

  @Test
  void readsEditorCommandArgumentsAndTerminalFlag() throws Exception {
    Path file = dir.resolve("config.json");
    Files.writeString(file, "{\"editor\": {\"command\": \"vim\", \"args\": [\"-n\"],"
        + " \"terminal\": true}}");
    SettingsFile.EditorSettings settings = SettingsFile.readEditor(file);
    assertEquals(Optional.of("vim"), settings.command());
    assertEquals(Optional.of(List.of("-n")), settings.args());
    assertTrue(settings.terminal());
  }

  @Test
  void rejectsInvalidSettings() throws Exception {
    Path file = dir.resolve("config.json");
    Files.writeString(file, "{\"editor\": {\"args\": \"-n\"}}");
    assertThrows(SettingsFile.InvalidSettingsException.class, () -> SettingsFile.readEditor(file));
    Files.writeString(file, "{");
    assertThrows(SettingsFile.InvalidSettingsException.class, () -> SettingsFile.readEditor(file));
  }
}
