package com.aieng.medhelp.platform.web;

import org.springframework.http.HttpStatus;

/** A typed API error carrying its code and HTTP status (spec §6). */
public class ApiException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public String code() {
        return code;
    }

    public HttpStatus status() {
        return status;
    }

    public Object body() {
        return new ApiError(code, getMessage());
    }

    public static ApiException validation(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    public static ApiException documentNotFound(String docId) {
        return new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document not found: " + docId);
    }

    public static ApiException fileTooLarge(String message) {
        return new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", message);
    }

    public static ApiException unsupportedFormat(String message) {
        return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_FORMAT", message);
    }

    public static ApiException noExtractableText() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_EXTRACTABLE_TEXT",
                "The file contains no extractable text.");
    }

    public static DuplicateDocumentException duplicate(String existingDocId) {
        return new DuplicateDocumentException(existingDocId);
    }

    /** 409 with {@code existingDocId} in the body (PLAT-S14). */
    public static final class DuplicateDocumentException extends ApiException {

        private final String existingDocId;

        DuplicateDocumentException(String existingDocId) {
            super(HttpStatus.CONFLICT, "DUPLICATE_DOCUMENT", "A document with identical content already exists.");
            this.existingDocId = existingDocId;
        }

        public String existingDocId() {
            return existingDocId;
        }

        @Override
        public Object body() {
            return new DuplicateApiError(code(), getMessage(), existingDocId);
        }
    }
}
