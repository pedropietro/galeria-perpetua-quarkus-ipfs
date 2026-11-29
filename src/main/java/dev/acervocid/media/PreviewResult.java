package dev.acervocid.media;

public record PreviewResult(
        String cid,
        int version,
        String codec,
        String multihashName,
        String digestHex,
        int digestBytes,
        long sizeBytes,
        String sha256,
        boolean alreadyInAcervo,
        String existingName) {
}
