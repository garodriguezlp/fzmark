package fzmark.adapter.storage;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fzmark.application.port.StoreException;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.InvalidBookmarkException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Versioned JSON schema mapping. Parsing validates the whole document before any bookmark is
 * returned; error messages name entries by index and never echo bookmark content.
 */
final class BookmarkDocument {
  static final int VERSION = 1;
  static final String EMPTY = "{\n  \"version\" : 1,\n  \"bookmarks\" : [ ]\n}\n";
  private static final Set<String> ROOT_FIELDS = Set.of("version", "bookmarks");
  private static final Set<String> BOOKMARK_FIELDS = Set.of("url", "name", "tags");
  private static final ObjectMapper MAPPER = new ObjectMapper(
      JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  private static final ObjectWriter WRITER = MAPPER.writer(new DefaultPrettyPrinter()
      .withObjectIndenter(new DefaultIndenter("  ", "\n"))
      .withArrayIndenter(new DefaultIndenter("  ", "\n")));

  /** Parsed, validated content plus any fields this version does not understand. */
  record Parsed(List<Bookmark> bookmarks, Set<String> unknownFields) {
    Optional<String> readOnlyReason() {
      if (unknownFields.isEmpty()) {
        return Optional.empty();
      }
      return Optional.of("The bookmark file contains fields this version of fzmark does not "
          + "support (" + String.join(", ", unknownFields) + "); it is read-only to avoid "
          + "dropping them. Remove them with /json, then reload.");
    }
  }

  private BookmarkDocument() {}

  static Parsed parse(byte[] bytes) throws StoreException {
    String text;
    try {
      text = StandardCharsets.UTF_8.newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(bytes)).toString();
    } catch (CharacterCodingException ex) {
      throw new StoreException(StoreException.Kind.MALFORMED,
          "The bookmark file is not valid UTF-8.");
    }
    JsonNode root;
    try {
      root = MAPPER.readTree(text);
    } catch (JsonProcessingException ex) {
      String where = ex.getLocation() == null ? ""
          : " at line " + ex.getLocation().getLineNr() + ", column "
              + ex.getLocation().getColumnNr();
      throw new StoreException(StoreException.Kind.MALFORMED,
          "The bookmark file is not valid JSON" + where + ".");
    }
    if (root == null || !root.isObject()) {
      throw invalid("The bookmark file must contain a JSON object.");
    }
    JsonNode version = root.get("version");
    if (version == null || !version.isIntegralNumber()) {
      throw invalid("The bookmark file must declare an integer \"version\".");
    }
    if (version.asInt() != VERSION || !version.canConvertToInt()) {
      throw new StoreException(StoreException.Kind.UNSUPPORTED_VERSION,
          "The bookmark file uses schema version " + version.asText()
              + "; this fzmark supports version " + VERSION + ".");
    }
    JsonNode entries = root.get("bookmarks");
    if (entries == null || !entries.isArray()) {
      throw invalid("The bookmark file must contain a \"bookmarks\" array.");
    }
    Set<String> unknown = new TreeSet<>();
    unknownFields(root, ROOT_FIELDS, "", unknown);
    List<Bookmark> bookmarks = new ArrayList<>(entries.size());
    Map<String, Integer> seen = new HashMap<>();
    for (int i = 0; i < entries.size(); i++) {
      Bookmark bookmark = bookmark(entries.get(i), i, unknown);
      Integer previous = seen.putIfAbsent(bookmark.url(), i);
      if (previous != null) {
        throw invalid("bookmarks[" + i + "].url duplicates bookmarks[" + previous + "].url.");
      }
      bookmarks.add(bookmark);
    }
    return new Parsed(List.copyOf(bookmarks), Set.copyOf(unknown));
  }

  static byte[] serialize(List<Bookmark> bookmarks) {
    ObjectNode root = MAPPER.createObjectNode();
    root.put("version", VERSION);
    ArrayNode entries = root.putArray("bookmarks");
    for (Bookmark bookmark : bookmarks) {
      ObjectNode entry = entries.addObject();
      entry.put("url", bookmark.url());
      bookmark.name().ifPresent(name -> entry.put("name", name));
      if (!bookmark.tags().isEmpty()) {
        ArrayNode tags = entry.putArray("tags");
        bookmark.tags().forEach(tags::add);
      }
    }
    try {
      return (WRITER.writeValueAsString(root) + "\n").getBytes(StandardCharsets.UTF_8);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Could not serialize bookmarks", ex);
    }
  }

  private static Bookmark bookmark(JsonNode entry, int index, Set<String> unknown)
      throws StoreException {
    String at = "bookmarks[" + index + "]";
    if (entry == null || !entry.isObject()) {
      throw invalid(at + " must be an object.");
    }
    unknownFields(entry, BOOKMARK_FIELDS, "bookmarks[].", unknown);
    JsonNode url = entry.get("url");
    if (url == null || !url.isTextual()) {
      throw invalid(at + ".url is required and must be a string.");
    }
    JsonNode name = entry.get("name");
    if (name != null && !name.isNull() && !name.isTextual()) {
      throw invalid(at + ".name must be a string.");
    }
    List<String> tags = new ArrayList<>();
    JsonNode tagNodes = entry.get("tags");
    if (tagNodes != null && !tagNodes.isNull()) {
      if (!tagNodes.isArray()) {
        throw invalid(at + ".tags must be an array of strings.");
      }
      for (JsonNode tag : tagNodes) {
        if (!tag.isTextual()) {
          throw invalid(at + ".tags must be an array of strings.");
        }
        tags.add(tag.asText());
      }
    }
    try {
      return new Bookmark(url.asText(),
          Optional.ofNullable(name == null || name.isNull() ? null : name.asText()), tags);
    } catch (InvalidBookmarkException ex) {
      throw invalid(at + ": " + ex.getMessage());
    }
  }

  private static void unknownFields(JsonNode node, Set<String> known, String prefix,
      Set<String> unknown) {
    for (Iterator<String> names = node.fieldNames(); names.hasNext(); ) {
      String name = names.next();
      if (!known.contains(name)) {
        unknown.add(prefix + name);
      }
    }
  }

  private static StoreException invalid(String message) {
    return new StoreException(StoreException.Kind.INVALID_DATA, message);
  }
}
