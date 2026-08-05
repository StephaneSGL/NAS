package nas.middleware;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.IOException;

@RestControllerAdvice
final class ApiExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(IOException.class)
    ResponseEntity<ApiError> handleStorageFailure(IOException error) {
        LOGGER.error("NAS storage operation failed", error);
        return ResponseEntity.status(503).body(new ApiError("storage_unavailable"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError> handleUploadTooLarge(MaxUploadSizeExceededException error) {
        LOGGER.warn("Rejected an upload above the configured size limit: {}", error.getMessage());
        return ResponseEntity.status(413).body(new ApiError("upload_too_large"));
    }

    record ApiError(String error) {}
}
