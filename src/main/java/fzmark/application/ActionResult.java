package fzmark.application;

/** Outcome of an explicit platform action such as open, copy or edit-file. */
public record ActionResult(boolean succeeded, String message) {
  public static ActionResult done(String message) {
    return new ActionResult(true, message);
  }

  public static ActionResult failed(String message) {
    return new ActionResult(false, message);
  }
}
