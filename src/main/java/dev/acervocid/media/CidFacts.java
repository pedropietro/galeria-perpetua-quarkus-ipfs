package dev.acervocid.media;

import java.util.HexFormat;

import dev.acervocid.ApiException;
import io.ipfs.cid.Cid;

public record CidFacts(
        String cid,
        int version,
        String codec,
        String multihashName,
        String digestHex,
        int digestBytes) {

    public static CidFacts of(String value) {
        Cid cid;
        try {
            cid = Cid.decode(value);
        } catch (RuntimeException failure) {
            throw new ApiException(400, "CID inválido.");
        }
        byte[] digest = cid.getHash();
        return new CidFacts(
                cid.toString(),
                (int) cid.version,
                cid.codec.name,
                cid.getType().name().replace('_', '-'),
                HexFormat.of().formatHex(digest),
                digest.length);
    }
}
