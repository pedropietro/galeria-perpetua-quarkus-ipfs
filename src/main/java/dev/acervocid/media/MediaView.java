package dev.acervocid.media;

import java.time.Instant;

public record MediaView(
        String cid,
        String name,
        String contentType,
        long sizeBytes,
        String sha256,
        String s3OriginalKey,
        String s3ThumbKey,
        String kuboCid,
        boolean cidMatchesKubo,
        PinStatus pinStatus,
        String pinDetail,
        Instant createdAt,
        int cidVersion,
        String codec,
        String multihashName,
        String digestHex,
        int digestBytes,
        Boolean blockPresent) {

    static MediaView from(MediaItem item, Boolean blockPresent) {
        return new MediaView(
                item.cid,
                item.name,
                item.contentType,
                item.sizeBytes,
                item.sha256,
                item.s3OriginalKey,
                item.s3ThumbKey,
                item.kuboCid,
                item.cidMatchesKubo,
                item.pinStatus,
                item.pinDetail,
                item.createdAt,
                item.cidVersion,
                item.codec,
                item.multihashName,
                item.digestHex,
                item.digestBytes,
                blockPresent);
    }
}
