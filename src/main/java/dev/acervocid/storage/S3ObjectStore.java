package dev.acervocid.storage;

import org.jboss.logging.Logger;

import dev.acervocid.AcervoConfig;
import dev.acervocid.ApiException;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

@ApplicationScoped
@IfBuildProfile(anyOf = { "dev", "prod" })
public class S3ObjectStore implements ObjectStore {

    private static final Logger LOG = Logger.getLogger(S3ObjectStore.class);

    @Inject
    S3Client s3;

    @Inject
    AcervoConfig config;

    @Override
    public void put(String key, byte[] body, String contentType) {
        try {
            s3.putObject(PutObjectRequest.builder()
                    .bucket(config.s3().bucket())
                    .key(key)
                    .contentType(contentType)
                    .contentLength((long) body.length)
                    .build(), RequestBody.fromBytes(body));
        } catch (S3Exception failure) {
            LOG.errorf(failure, "Falha ao gravar s3://%s/%s", config.s3().bucket(), key);
            throw new ApiException(502, "Não foi possível gravar o objeto no S3 (" + key + ").");
        }
    }

    @Override
    public byte[] get(String key) {
        try {
            return s3.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(config.s3().bucket())
                    .key(key)
                    .build()).asByteArray();
        } catch (NoSuchKeyException failure) {
            throw new ApiException(404, "Objeto ausente no S3: " + key);
        } catch (S3Exception failure) {
            LOG.errorf(failure, "Falha ao ler s3://%s/%s", config.s3().bucket(), key);
            throw new ApiException(502, "Não foi possível ler o objeto no S3 (" + key + ").");
        }
    }

    @Override
    public boolean exists(String key) {
        try {
            s3.headObject(HeadObjectRequest.builder().bucket(config.s3().bucket()).key(key).build());
            return true;
        } catch (NoSuchKeyException failure) {
            return false;
        } catch (S3Exception failure) {
            if (failure.statusCode() == 404) {
                return false;
            }
            throw new ApiException(502, "Não foi possível consultar o objeto no S3 (" + key + ").");
        }
    }
}
