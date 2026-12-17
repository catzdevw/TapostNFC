package ph.tapost.profiles;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import ph.tapost.common.web.ApiFailure;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

@Service
public class ProfileAvatarService {
    private static final long MAX_FILE=5L*1024*1024;
    private final ProfileService profiles;
    private final ProfileAssetRepository assets;
    private final ObjectProvider<S3Client> storage;
    private final String bucket;

    public ProfileAvatarService(ProfileService profiles,ProfileAssetRepository assets,
        ObjectProvider<S3Client> storage,@Value("${tapost.assets.bucket}") String bucket){
        this.profiles=profiles;this.assets=assets;this.storage=storage;this.bucket=bucket;
    }
    private S3Client requireStorage() {
        S3Client client=storage.getIfAvailable();
        if(client==null)throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,"AVATAR_STORAGE_UNAVAILABLE",
            "Profile image storage is not configured.");
        return client;
    }
    private ApiFailure invalid(){
        return new ApiFailure(HttpStatus.UNPROCESSABLE_ENTITY,"INVALID_AVATAR",
            "Upload a valid PNG or JPEG under 5 MB, up to 4000 px and 12 megapixels.");
    }
    private byte[] sanitize(MultipartFile file) {
        if(file==null || file.isEmpty() || file.getSize()>MAX_FILE)throw invalid();
        try {
            byte[] input=file.getBytes();
            boolean png=input.length>8 && Arrays.equals(Arrays.copyOf(input,8),
                new byte[]{(byte)137,80,78,71,13,10,26,10});
            boolean jpeg=input.length>3 && (input[0]&255)==255 && (input[1]&255)==216 && (input[2]&255)==255;
            if(!png && !jpeg)throw invalid();
            try(ImageInputStream stream=ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
                if(stream==null)throw invalid();
                Iterator<ImageReader> readers=ImageIO.getImageReaders(stream);
                if(!readers.hasNext())throw invalid();
                ImageReader reader=readers.next();
                try {
                    reader.setInput(stream,true,true);
                    int w=reader.getWidth(0),h=reader.getHeight(0);
                    if(w<1 || h<1 || w>4000 || h>4000 || (long)w*h>12_000_000)throw invalid();
                    BufferedImage decoded=reader.read(0);
                    if(decoded==null)throw invalid();
                    BufferedImage clean=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
                    var g=clean.createGraphics();
                    try{g.drawImage(decoded,0,0,null);}finally{g.dispose();}
                    ByteArrayOutputStream output=new ByteArrayOutputStream();
                    if(!ImageIO.write(clean,"png",output) || output.size()>8*1024*1024)throw invalid();
                    return output.toByteArray();
                } finally {reader.dispose();}
            }
        }catch(ApiFailure ex){throw ex;}
        catch(IOException|IllegalArgumentException ex){throw invalid();}
    }
    private void removeAfterCommit(S3Client s3,ProfileAsset old) {
        if(old==null)return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
            @Override public void afterCommit(){
                try{s3.deleteObject(b -> b.bucket(old.getBucket()).key(old.getObjectKey()));}
                catch(SdkException ignored){
                    // A failed cleanup is an orphan, not an exposure. Reconcile via storage inventory.
                    org.slf4j.LoggerFactory.getLogger(ProfileAvatarService.class)
                        .warn("Profile avatar replacement cleanup deferred");
                }
            }
        });
    }
    @Transactional
    public void upload(String principal,MultipartFile file) {
        Profile profile=profiles.own(principal);
        if(profile.getStatus().equals("SUSPENDED"))
            throw new ApiFailure(HttpStatus.FORBIDDEN,"PROFILE_SUSPENDED","Contact StraightUp support.");
        byte[] clean=sanitize(file);
        S3Client s3=requireStorage();
        String key="profile-avatars/"+profile.getId()+"/"+UUID.randomUUID()+".png";
        try{s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType("image/png").build(),
                RequestBody.fromBytes(clean));}
        catch(SdkException ex){throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,
            "AVATAR_STORAGE_UNAVAILABLE","Profile image storage is temporarily unavailable.");}
        var previous=assets.findByProfileId(profile.getId()).orElse(null);
        if(previous!=null){assets.delete(previous);assets.flush();}
        assets.saveAndFlush(new ProfileAsset(profile.getId(),profile.getOwnerId(),key,bucket,clean.length));
        // Rollback deletes the new key; commit deletes the replaced key. Never serve old private assets publicly.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
            @Override public void afterCompletion(int status){
                if(status!=STATUS_COMMITTED){
                    try{s3.deleteObject(b -> b.bucket(bucket).key(key));}catch(SdkException ignored){}
                }
            }
        });
        removeAfterCommit(s3,previous);
    }
    @Transactional
    public void remove(String principal) {
        Profile profile=profiles.own(principal);
        if(profile.getStatus().equals("SUSPENDED"))
            throw new ApiFailure(HttpStatus.FORBIDDEN,"PROFILE_SUSPENDED","Contact StraightUp support.");
        ProfileAsset previous=assets.findByProfileId(profile.getId()).orElse(null);
        if(previous!=null){
            S3Client s3=requireStorage();
            assets.delete(previous);
            removeAfterCommit(s3,previous);
        }
    }
    private byte[] read(ProfileAsset asset) {
        try {return requireStorage().getObjectAsBytes(GetObjectRequest.builder()
                .bucket(asset.getBucket()).key(asset.getObjectKey()).build()).asByteArray();}
        catch(SdkException ex){throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,
            "AVATAR_STORAGE_UNAVAILABLE","Profile image is temporarily unavailable.");}
    }
    @Transactional(readOnly=true)
    public byte[] ownAvatar(String principal) {
        Profile p=profiles.own(principal);
        ProfileAsset asset=assets.findByProfileId(p.getId()).orElseThrow(() ->
            new ApiFailure(HttpStatus.NOT_FOUND,"AVATAR_NOT_FOUND","Profile image not found."));
        return read(asset);
    }
    @Transactional(readOnly=true)
    public byte[] publicAvatar(String slug) {
        Profile p=profiles.published(slug);
        ProfileAsset asset=assets.findByProfileId(p.getId()).orElseThrow(() ->
            new ApiFailure(HttpStatus.NOT_FOUND,"AVATAR_NOT_FOUND","Profile image not found."));
        return read(asset);
    }
}
