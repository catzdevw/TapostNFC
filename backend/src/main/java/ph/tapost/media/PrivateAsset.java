package ph.tapost.media;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="assets")
public class PrivateAsset {
    @Id private UUID id=UUID.randomUUID();
    @Column(name="order_id",nullable=false,unique=true) private UUID orderId;
    @Column(nullable=false,length=120) private String bucket;
    @Column(name="object_key",nullable=false,unique=true,length=255) private String objectKey;
    @Column(name="mime_type",nullable=false,length=50) private String mimeType;
    @Column(name="size_bytes",nullable=false) private long sizeBytes;
    @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
    protected PrivateAsset() {}
    public PrivateAsset(UUID orderId,String bucket,String objectKey,long sizeBytes) {
        this.orderId=orderId;this.bucket=bucket;this.objectKey=objectKey;
        this.sizeBytes=sizeBytes;this.mimeType="image/png";
    }
    public String getBucket() { return bucket; }
    public String getObjectKey() { return objectKey; }
}
