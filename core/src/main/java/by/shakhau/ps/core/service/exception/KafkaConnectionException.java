package by.shakhau.ps.core.service.exception;

public class KafkaConnectionException extends RuntimeException {
    public KafkaConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
