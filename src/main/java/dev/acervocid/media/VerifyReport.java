package dev.acervocid.media;

public record VerifyReport(
        String cid,
        boolean blockPresent,
        int rootBlockBytes,
        boolean rawBlockMatchesPayload,
        boolean ipfsBytesMatchStoredHash,
        boolean s3BytesMatchStoredHash,
        boolean recomputedCidMatches,
        String recomputedCid,
        String storedSha256,
        String ipfsSha256,
        String s3Sha256,
        long ipfsBytesRead,
        boolean intact) {
}
