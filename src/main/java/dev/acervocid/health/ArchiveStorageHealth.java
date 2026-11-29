package dev.acervocid.health;

import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;

import dev.acervocid.AcervoConfig;
import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;

@Readiness
@ApplicationScoped
@IfBuildProfile(anyOf = { "dev", "prod" })
public class ArchiveStorageHealth implements HealthCheck {

    @Inject
    S3Client s3;

    @Inject
    AcervoConfig config;

    @Override
    public HealthCheckResponse call() {
        String bucket = config.s3().bucket();
        try {
            s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            return HealthCheckResponse.named("acervo-s3").up().withData("bucket", bucket).build();
        } catch (RuntimeException failure) {
            return HealthCheckResponse.named("acervo-s3").down().withData("bucket", bucket).build();
        }
    }
}
