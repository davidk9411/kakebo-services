package io.github.davidk9411.kakebo.parser;

public class PaystubParseException extends Exception {
    public PaystubParseException(String message) {
        super(message);
    }

    public PaystubParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
