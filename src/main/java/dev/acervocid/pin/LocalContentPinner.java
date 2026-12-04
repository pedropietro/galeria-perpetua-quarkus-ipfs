package dev.acervocid.pin;

import java.io.ByteArrayInputStream;

import dev.acervocid.media.PinStatus;
import io.quarkiverse.ipfs.runtime.DagService;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * Test double. Re-imports through DagService so the upload flow can assert that
 * the same bytes still produce the same CID when the pin step runs.
 * KuboClient.addFile asks Kubo for this same UnixFS layout, so the stand-in CID
 * is the one a real pin would return.
 */
@ApplicationScoped
@IfBuildProfile("test")
public class LocalContentPinner implements ContentPinner {

    @Inject
    DagService dag;

    @Override
    public PinOutcome pin(byte[] data) {
        String cid = dag.addFile(new ByteArrayInputStream(data)).join();
        return new PinOutcome(cid, PinStatus.PINNED, "pinner local de teste");
    }
}
