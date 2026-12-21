package fzmark.adapter.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UpdateCheckerTest {
  private HttpServer server;
  private final AtomicInteger status = new AtomicInteger(200);
  private final AtomicReference<String> body = new AtomicReference<>("{}");

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/latest", exchange -> {
      byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(status.get(), bytes.length);
      try (OutputStream out = exchange.getResponseBody()) {
        out.write(bytes);
      }
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private UpdateChecker checker(String current) {
    return new UpdateChecker(current,
        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/latest"));
  }

  private void latest(int code, String responseBody) {
    status.set(code);
    body.set(responseBody);
  }

  @Test
  void reportsNewerRelease() {
    latest(200, "{\"tag_name\":\"v0.10.0\"}");
    var release = checker("0.9.7").check();
    assertTrue(release.isPresent());
    assertEquals("0.10.0", release.get().version());
  }

  @Test
  void quietWhenCurrentOrAhead() {
    latest(200, "{\"tag_name\":\"v0.2.0\"}");
    assertTrue(checker("0.2.0").check().isEmpty());
    assertTrue(checker("0.3.0").check().isEmpty());
  }

  @Test
  void quietForSnapshotBuildsAndFailures() {
    latest(200, "{\"tag_name\":\"v9.0.0\"}");
    assertTrue(checker("0.1.0-SNAPSHOT").check().isEmpty());
    latest(500, "oops");
    assertTrue(checker("0.1.0").check().isEmpty());
    latest(200, "not json");
    assertTrue(checker("0.1.0").check().isEmpty());
  }
}
