package dev.acervocid;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;

import io.ipfs.cid.Cid;
import io.ipfs.multihash.Multihash;
import io.quarkiverse.ipfs.runtime.BlockService;
import io.quarkiverse.ipfs.runtime.DagService;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class CidDeterminismTest {

    @Inject
    DagService dag;

    @Inject
    BlockService blocks;

    @Test
    void sameBytesAlwaysProduceTheSameCid() {
        byte[] payload = "acervo-cid: os mesmos bytes".getBytes(StandardCharsets.UTF_8);
        String first = dag.addFile(new ByteArrayInputStream(payload)).join();
        String again = dag.addFile(new ByteArrayInputStream(payload)).join();
        assertEquals(first, again);
        // The named overload is deprecated and ignores the name. The CID stays address-only.
        String renamed = dag.addFile("outro-nome.txt", new ByteArrayInputStream(payload)).join();
        assertEquals(first, renamed);

        byte[] flipped = payload.clone();
        flipped[0] = (byte) (flipped[0] ^ 0x01);
        String different = dag.addFile("um.txt", new ByteArrayInputStream(flipped)).join();
        assertNotEquals(first, different);

        assertArrayEquals(payload, dag.getFile(first).join());
        ByteArrayOutputStream streamed = new ByteArrayOutputStream();
        long written = dag.writeFile(first, streamed).join();
        assertEquals(payload.length, written);
        assertArrayEquals(payload, streamed.toByteArray());

        assertTrue(blocks.has(first).join());
        assertArrayEquals(payload, blocks.get(first).join());

        String absent = Cid.buildCidV1(Cid.Codec.Raw, Multihash.Type.sha2_256, new byte[32]).toString();
        assertFalse(blocks.has(absent).join());
    }
}
