package com.udaan.image;

/** A user-facing processing failure with a stable reason code and matching HTTP status. */
public class ImageProcessingException extends RuntimeException {

    public enum Reason {
        EMPTY_FILE(400),
        FILE_TOO_LARGE(413),
        UNSUPPORTED_FORMAT(415),
        INVALID_IMAGE(400),
        CORRUPTED_IMAGE(400),
        IMAGE_TOO_LARGE(413),
        IMAGE_TOO_SMALL(400),
        PROCESSING_FAILED(500);

        public final int httpStatus;

        Reason(int httpStatus) {
            this.httpStatus = httpStatus;
        }
    }

    private final Reason reason;

    public ImageProcessingException(Reason reason, String message) {
        this(reason, message, null);
    }

    public ImageProcessingException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
