package dev.acervocid.media;

import java.time.Instant;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Entity
@Table(name = "media_item")
public class MediaItem extends PanacheEntity {

    @Column(nullable = false, unique = true, length = 160)
    public String cid;

    @Column(nullable = false, length = 240)
    public String name;

    @Column(nullable = false, length = 180)
    public String contentType;

    @Column(nullable = false)
    public long sizeBytes;

    @Column(nullable = false, length = 64)
    public String sha256;

    @Column(nullable = false, length = 220)
    public String s3OriginalKey;

    @Column(nullable = false, length = 220)
    public String s3ThumbKey;

    @Column(length = 160)
    public String kuboCid;

    public boolean cidMatchesKubo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    public PinStatus pinStatus;

    @Column(length = 480)
    public String pinDetail;

    @Column(nullable = false)
    public Instant createdAt;

    public int cidVersion;

    @Column(nullable = false, length = 40)
    public String codec;

    @Column(nullable = false, length = 40)
    public String multihashName;

    @Column(nullable = false, length = 256)
    public String digestHex;

    public int digestBytes;
}
