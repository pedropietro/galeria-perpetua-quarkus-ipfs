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
 * The real Kubo pinner is not interchangeable: KuboClient.addFile does not ask for raw leaves.
 */
@ApplicationScoped
@IfBuildProfile("test")
public class LocalContentPinner implements ContentPinner {

    @Inject
    DagService dag;

    @Override
    public PinOutcome pin(byte[] data) {
        String cid = dag.addFile("pin.bin", new ByteArrayInputStream(data)).join();
        return new PinOutcome(cid, PinStatus.PINNED, "pinner local de teste");
    }
}
