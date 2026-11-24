package ph.tapost.commerce;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import ph.tapost.common.web.ApiFailure;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

/** Optional, private-only payment receipt; never treated as evidence of actual settled funds. */
@Service
public class PaymentProofStorage {
    public record Proof(String bucket,String key){}
    private final ObjectProvider<S3Client> storage;
    private final String bucket;
    public PaymentProofStorage(ObjectProvider<S3Client> storage,
        @Value("${tapost.assets.bucket}") String bucket){this.storage=storage;this.bucket=bucket;}
    private ApiFailure invalid(){return new ApiFailure(HttpStatus.UNPROCESSABLE_ENTITY,"INVALID_PROOF",
        "Provide a valid PNG or JPEG up to 5 MB, 4000px and 12 megapixels.");}
    public Proof save(UUID orderId,MultipartFile source){
        if(source==null||source.isEmpty())return null;
        if(source.getSize()>5L*1024*1024)throw invalid();
        S3Client s3=storage.getIfAvailable();
        if(s3==null)throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,"PROOF_STORAGE_DISABLED",
            "Private payment proof storage is unavailable.");
        try{
            byte[] raw=source.getBytes();
            boolean png=raw.length>8 && Arrays.equals(Arrays.copyOf(raw,8),
                new byte[]{(byte)137,80,78,71,13,10,26,10});
            boolean jpeg=raw.length>3 && (raw[0]&255)==255 && (raw[1]&255)==216 && (raw[2]&255)==255;
            if(!png&&!jpeg)throw invalid();
            byte[] safe;
            try(ImageInputStream in=ImageIO.createImageInputStream(new ByteArrayInputStream(raw))){
                if(in==null)throw invalid();
                Iterator<ImageReader> it=ImageIO.getImageReaders(in);
                if(!it.hasNext())throw invalid();
                ImageReader reader=it.next();
                try{
                    reader.setInput(in,true,true);
                    int w=reader.getWidth(0),h=reader.getHeight(0);
                    if(w<1||h<1||w>4000||h>4000||(long)w*h>12_000_000)throw invalid();
                    BufferedImage decoded=reader.read(0);
                    if(decoded==null)throw invalid();
                    BufferedImage clean=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
                    var g=clean.createGraphics();
                    try{g.drawImage(decoded,0,0,null);}finally{g.dispose();}
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    if(!ImageIO.write(clean,"png",out)||out.size()>8*1024*1024)throw invalid();
                    safe=out.toByteArray();
                }finally{reader.dispose();}
            }
            String key="payment-proofs/"+orderId+"/"+UUID.randomUUID()+".png";
            s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType("image/png").build(),
                RequestBody.fromBytes(safe));
            // If the enclosing DB transaction aborts, do not retain an orphaned financial image.
            if(TransactionSynchronizationManager.isSynchronizationActive())
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
                    @Override public void afterCompletion(int status){
                        if(status!=STATUS_COMMITTED){
                            try{s3.deleteObject(b->b.bucket(bucket).key(key));}
                            catch(SdkException ignored){}
                        }
                    }
                });
            return new Proof(bucket,key);
        }catch(ApiFailure ex){throw ex;}
        catch(IOException|IllegalArgumentException ex){throw invalid();}
        catch(SdkException ex){throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,"PROOF_STORAGE_UNAVAILABLE",
            "Private payment proof storage is unavailable.");}
    }
    public byte[] read(Proof proof){
        try{
            return storage.getObject().getObjectAsBytes(GetObjectRequest.builder()
                .bucket(proof.bucket()).key(proof.key()).build()).asByteArray();
        }catch(SdkException ex){throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,"PROOF_STORAGE_UNAVAILABLE",
            "Payment proof is temporarily unavailable.");}
    }
}
