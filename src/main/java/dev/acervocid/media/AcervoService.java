package dev.acervocid.media;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

import org.jboss.logging.Logger;

import dev.acervocid.ApiException;
import dev.acervocid.pin.ContentPinner;
import dev.acervocid.pin.PinOutcome;
import dev.acervocid.storage.ObjectStore;
import io.quarkiverse.ipfs.runtime.BlockService;
import io.quarkiverse.ipfs.runtime.DagService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

@ApplicationScoped
public class AcervoService {

    static final int MAX_BYTES = 16 * 1024 * 1024;

    private static final Logger LOG = Logger.getLogger(AcervoService.class);

    @Inject
    DagService dag;

    @Inject
    BlockService blocks;

    @Inject
    ObjectStore objects;

    @Inject
    ContentPinner pinner;

    @Inject
    Thumbnailer thumbnailer;

    public PreviewResult preview(String filename, byte[] bytes) {
        byte[] payload = requireBytes(bytes);
        String cid = importCid(filename, payload);
        CidFacts facts = CidFacts.of(cid);
        MediaItem existing = inTx(() -> MediaItem.find("cid", cid).firstResult());
        return new PreviewResult(
                facts.cid(),
                facts.version(),
                facts.codec(),
                facts.multihashName(),
                facts.digestHex(),
                facts.digestBytes(),
                payload.length,
                Hashes.sha256(payload),
                existing != null,
                existing == null ? null : existing.name);
    }

    public IngestResult ingest(String name, String filename, String contentType, byte[] bytes) {
        byte[] payload = requireBytes(bytes);
        String cid = importCid(filename, payload);
        MediaItem existing = inTx(() -> MediaItem.find("cid", cid).firstResult());
        if (existing != null) {
            return new IngestResult(true, "Estes bytes já estavam no acervo. O CID não mudou.", view(existing));
        }

        String displayName = displayName(name, filename);
        String type = contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
        String originalKey = "originals/" + cid;
        String thumbKey = "thumbs/" + cid + ".jpg";
        objects.put(originalKey, payload, type);
        objects.put(thumbKey, thumbnailer.jpeg(payload, type, displayName, cid), "image/jpeg");

        PinOutcome pin = pinner.pin(payload);
        boolean matches = cid.equals(pin.kuboCid());
        if (!matches) {
            LOG.infof("CID do DagService %s difere do CID do Kubo %s (status %s).", cid, pin.kuboCid(), pin.status());
        }

        CidFacts facts = CidFacts.of(cid);
        MediaItem item = new MediaItem();
        item.cid = cid;
        item.name = displayName;
        item.contentType = type;
        item.sizeBytes = payload.length;
        item.sha256 = Hashes.sha256(payload);
        item.s3OriginalKey = originalKey;
        item.s3ThumbKey = thumbKey;
        item.kuboCid = pin.kuboCid();
        item.cidMatchesKubo = matches;
        item.pinStatus = pin.status();
        item.pinDetail = trim(pin.detail());
        item.createdAt = Instant.now();
        item.cidVersion = facts.version();
        item.codec = facts.codec();
        item.multihashName = facts.multihashName();
        item.digestHex = facts.digestHex();
        item.digestBytes = facts.digestBytes();
        inTx(() -> {
            item.persist();
            return null;
        });
        return new IngestResult(false, "Ficha gravada. A identidade do arquivo é este CID.", view(item));
    }

    public List<MediaView> list() {
        List<MediaItem> items = inTx(() -> MediaItem.<MediaItem>listAll().stream()
                .sorted((left, right) -> right.createdAt.compareTo(left.createdAt))
                .toList());
        return items.stream().map(item -> MediaView.from(item, null)).toList();
    }

    public MediaView get(String cid) {
        return view(require(cid));
    }

    public MediaItem requireItem(String cid) {
        return require(cid);
    }

    public byte[] original(String cid) {
        return objects.get(require(cid).s3OriginalKey);
    }

    public byte[] thumbnail(String cid) {
        return objects.get(require(cid).s3ThumbKey);
    }

    public VerifyReport verify(String cid) {
        MediaItem item = require(cid);
        boolean present = blocks.has(item.cid).join();
        byte[] root = blocks.get(item.cid).join();
        byte[] fromIpfs = readIpfs(item.cid);
        String ipfsSha = Hashes.sha256(fromIpfs);
        byte[] fromS3 = objects.get(item.s3OriginalKey);
        String s3Sha = Hashes.sha256(fromS3);
        String recomputed = importCid(item.name, fromS3);
        boolean rawMatches = !"raw".equals(item.codec) || java.util.Arrays.equals(root, fromS3);
        boolean ipfsOk = ipfsSha.equals(item.sha256) && fromIpfs.length == item.sizeBytes;
        boolean s3Ok = s3Sha.equals(item.sha256) && fromS3.length == item.sizeBytes;
        boolean cidOk = item.cid.equals(recomputed);
        return new VerifyReport(
                item.cid,
                present,
                root.length,
                rawMatches,
                ipfsOk,
                s3Ok,
                cidOk,
                recomputed,
                item.sha256,
                ipfsSha,
                s3Sha,
                fromIpfs.length,
                present && rawMatches && ipfsOk && s3Ok && cidOk);
    }

    public MediaView retryPin(String cid) {
        MediaItem item = require(cid);
        byte[] payload = objects.get(item.s3OriginalKey);
        PinOutcome pin = pinner.pin(payload);
        inTx(() -> {
            MediaItem managed = MediaItem.find("cid", item.cid).firstResult();
            managed.kuboCid = pin.kuboCid();
            managed.cidMatchesKubo = item.cid.equals(pin.kuboCid());
            managed.pinStatus = pin.status();
            managed.pinDetail = trim(pin.detail());
            return null;
        });
        item.kuboCid = pin.kuboCid();
        item.cidMatchesKubo = item.cid.equals(pin.kuboCid());
        item.pinStatus = pin.status();
        item.pinDetail = trim(pin.detail());
        return view(item);
    }

    private byte[] readIpfs(String cid) {
        try {
            ByteArrayOutputStream copy = new ByteArrayOutputStream();
            long written = dag.writeFile(cid, copy).join();
            if (written != copy.size()) {
                throw new ApiException(502, "A leitura UnixFS não fechou a contagem de bytes.");
            }
            byte[] streamed = copy.toByteArray();
            byte[] loaded = dag.getFile(cid).join();
            if (!java.util.Arrays.equals(streamed, loaded)) {
                throw new ApiException(502, "DagService.writeFile e getFile devolveram bytes diferentes.");
            }
            return streamed;
        } catch (ApiException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new ApiException(502, "Não foi possível reler o arquivo no nó IPFS.");
        }
    }

    private MediaView view(MediaItem item) {
        return MediaView.from(item, blocks.has(item.cid).join());
    }

    private MediaItem require(String rawCid) {
        String cid = CidFacts.of(rawCid).cid();
        MediaItem item = inTx(() -> MediaItem.find("cid", cid).firstResult());
        if (item == null) {
            throw new ApiException(404, "Não há ficha para este CID.");
        }
        return item;
    }

    private static <T> T inTx(Supplier<T> work) {
        return QuarkusTransaction.requiringNew().call(work::get);
    }

    private String importCid(String filename, byte[] payload) {
        String leafName = filename == null || filename.isBlank() ? "arquivo.bin" : filename;
        try {
            return dag.addFile(leafName, new ByteArrayInputStream(payload)).join();
        } catch (RuntimeException failure) {
            LOG.error("DagService.addFile falhou.", failure);
            throw new ApiException(502, "O nó IPFS não importou o arquivo.");
        }
    }

    private static byte[] requireBytes(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new ApiException(400, "O arquivo está vazio.");
        }
        if (bytes.length > MAX_BYTES) {
            throw new ApiException(400, "O arquivo passa de 16 MiB. Esta amostra para nesse tamanho.");
        }
        return bytes;
    }

    static String displayName(String name, String filename) {
        String chosen = name == null || name.isBlank() ? filename : name;
        if (chosen == null || chosen.isBlank()) {
            return "sem nome";
        }
        String leaf = chosen.replace('\\', '/');
        int slash = leaf.lastIndexOf('/');
        if (slash >= 0) {
            leaf = leaf.substring(slash + 1);
        }
        leaf = leaf.replaceAll("[\\p{Cntrl}]", "").trim();
        if (leaf.isBlank()) {
            return "sem nome";
        }
        return leaf.length() > 180 ? leaf.substring(0, 180) : leaf;
    }

    private static String trim(String detail) {
        if (detail == null) {
            return null;
        }
        return detail.length() > 480 ? detail.substring(0, 480) : detail;
    }
}
