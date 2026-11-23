package ph.tapost.profiles;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="profile_assets")
public class ProfileAsset {
    @Id private UUID id=UUID.randomUUID();
    @Column(name="profile_id",nullable=false,unique=true) private UUID profileId;
    @Column(name="owner_user_id",nullable=false) private UUID ownerId;
    @Column(name="object_key",nullable=false,unique=true,length=255) private String objectKey;
    @Column(nullable=false,length=120) private String bucket;
    @Column(name="media_type",nullable=false,length=32) private String mediaType="image/png";
    @Column(name="size_bytes",nullable=false) private long sizeBytes;
    @Column(name="created_at",nullable=false) private Instant createdAt=Instant.now();
    protected ProfileAsset(){}
    public ProfileAsset(UUID profileId,UUID ownerId,String objectKey,String bucket,long bytes){
        this.profileId=profileId;this.ownerId=ownerId;this.objectKey=objectKey;this.bucket=bucket;this.sizeBytes=bytes;
    }
    public String getObjectKey(){return objectKey;}
    public String getBucket(){return bucket;}
    public UUID getOwnerId(){return ownerId;}
}
