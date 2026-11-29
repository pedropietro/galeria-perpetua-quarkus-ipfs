package dev.acervocid.storage;

import org.jboss.logging.Logger;

import dev.acervocid.AcervoConfig;
import io.quarkus.arc.profile.IfBuildProfile;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.S3Exception;

@ApplicationScoped
@IfBuildProfile(anyOf = { "dev", "prod" })
public class BucketBootstrap {

    private static final Logger LOG = Logger.getLogger(BucketBootstrap.class);

    @Inject
    S3Client s3;

    @Inject
    AcervoConfig config;

    void onStart(@Observes StartupEvent event) {
        if (!config.s3().ensureBucket()) {
            return;
        }
        String bucket = config.s3().bucket();
        try {
            s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            LOG.infof("Bucket S3 %s já existe.", bucket);
        } catch (NoSuchBucketException missing) {
            create(bucket);
        } catch (S3Exception failure) {
            if (failure.statusCode() == 404) {
                create(bucket);
            } else {
                LOG.warnf(failure, "Não foi possível consultar o bucket %s. O upload vai falhar até o S3 responder.", bucket);
            }
        } catch (RuntimeException failure) {
            LOG.warnf(failure, "S3 indisponível na subida. Suba o Floci ou deixe o Dev Service terminar.");
        }
    }

    private void create(String bucket) {
        try {
            s3.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            LOG.infof("Bucket S3 %s criado.", bucket);
        } catch (RuntimeException failure) {
            LOG.warnf(failure, "Não foi possível criar o bucket %s.", bucket);
        }
    }
}
