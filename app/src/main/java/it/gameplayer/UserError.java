package it.gameplayer;

import java.io.IOException;

/** A storage error whose message is resolved by the presentation layer. */
final class UserError extends IOException {
  final String messageKey;

  UserError(String messageKey) {
    this(messageKey, null);
  }

  UserError(String messageKey, Throwable cause) {
    super(messageKey, cause);
    this.messageKey = messageKey;
  }
}
