package dev.acervocid.pin;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletionException;

import org.jboss.logging.Logger;

import dev.acervocid.media.PinStatus;
import io.quarkiverse.ipfs.runtime.KuboClient;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
@IfBuildProfile(anyOf = { "dev", "prod" })
public class KuboContentPinner implements ContentPinner {

    private static final Logger LOG = Logger.getLogger(KuboContentPinner.class);

    @Inject
    KuboClient kubo;

    @Inject
    @ConfigProperty(name = "quarkus.ipfs.kubo.api-url")
    String apiUrl;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    @Override
    public PinOutcome pin(byte[] data) {
        String kuboCid;
        try (var input = new ByteArrayInputStream(data)) {
            kuboCid = kubo.addFile(input, true).join();
        } catch (Exception failure) {
            LOG.warn("Kubo recusou o add com pin.", unwrap(failure));
            return new PinOutcome(null, PinStatus.FAILED, message(failure));
        }
        try {
            if (listed(kuboCid)) {
                return new PinOutcome(kuboCid, PinStatus.PINNED, "pin/ls confirmou o CID devolvido pelo Kubo");
            }
            return new PinOutcome(kuboCid, PinStatus.FAILED, "o add terminou, mas pin/ls não lista esse CID");
        } catch (Exception failure) {
            LOG.warnf(unwrap(failure), "pin/ls falhou para %s", kuboCid);
            return new PinOutcome(kuboCid, PinStatus.FAILED, "add ok, pin/ls falhou: " + message(failure));
        }
    }

    private boolean listed(String cid) throws Exception {
        String base = apiUrl.replaceAll("/+$", "");
        URI uri = URI.create(base + "/api/v0/pin/ls?arg=" + URLEncoder.encode(cid, StandardCharsets.UTF_8) + "&type=all");
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(8))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        return response.statusCode() == 200 && response.body() != null && response.body().contains(cid);
    }

    private static Throwable unwrap(Throwable failure) {
        Throwable current = failure;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static String message(Throwable failure) {
        Throwable current = unwrap(failure);
        String text = current.getMessage();
        if (text == null || text.isBlank()) {
            text = current.getClass().getSimpleName();
        }
        return text.length() > 420 ? text.substring(0, 420) : text;
    }
}
