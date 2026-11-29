package dev.acervocid.node;

import dev.acervocid.AcervoConfig;
import io.quarkiverse.ipfs.runtime.IpnsService;
import io.smallrye.common.annotation.Blocking;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@Path("/api/node")
@Blocking
@Produces(MediaType.APPLICATION_JSON)
public class NodeResource {

    @Inject
    IpnsService ipns;

    @Inject
    AcervoConfig config;

    @Inject
    @ConfigProperty(name = "quarkus.ipfs.storage-path")
    String storagePath;

    @Inject
    @ConfigProperty(name = "quarkus.ipfs.kubo.api-url")
    String kuboApiUrl;

    @GET
    public NodeView node() {
        return new NodeView(
                ipns.getLocalIpnsName(),
                "FILE",
                storagePath,
                kuboApiUrl,
                true,
                config.s3().bucket(),
                config.kubo().gatewayUrl(),
                "O nó Nabu embutido não oferece pin. O pin sai por KuboClient.addFile(entrada, true).");
    }

    public record NodeView(
            String peerId,
            String storageType,
            String storagePath,
            String kuboApiUrl,
            boolean kuboEnabled,
            String bucket,
            String kuboGatewayUrl,
            String pinning) {
    }
}
