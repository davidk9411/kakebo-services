package io.github.davidk9411.kakebo.parser;

public class KakeboParseException extends Exception {
    public KakeboParseException(String message) {
        super(message);
    }

    public KakeboParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
