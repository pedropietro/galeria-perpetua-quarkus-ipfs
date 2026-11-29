package dev.acervocid.media;

public record IngestResult(boolean duplicate, String message, MediaView item) {
}
