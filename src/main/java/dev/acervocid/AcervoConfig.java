package dev.acervocid;

import io.smallrye.config.ConfigMapping;

@ConfigMapping(prefix = "acervo")
public interface AcervoConfig {

    S3 s3();

    Kubo kubo();

    interface S3 {
        String bucket();

        boolean ensureBucket();
    }

    interface Kubo {
        String gatewayUrl();
    }
}
