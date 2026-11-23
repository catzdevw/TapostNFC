package ph.tapost.media;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Iterator;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ph.tapost.common.web.ApiFailure;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** Private-only S3 object storage. Strips EXIF/metadata via ImageIO PNG re-encoding. */
@Service
@ConditionalOnProperty(prefix="tapost.assets",name="enabled",havingValue="true")
public class PrivateArtworkStorage {
    private static final long MAX_FILE=5L*1024*1024;
    private final S3Client s3;
    private final String bucket;
    public PrivateArtworkStorage(S3Client s3,@Value("${tapost.assets.bucket}") String bucket) {
        this.s3=s3;this.bucket=bucket;
    }
    public PrivateAsset store(UUID orderId,MultipartFile file) {
        if (file.getSize()<1 || file.getSize()>MAX_FILE) throw invalid();
        try {
            byte[] raw=file.getBytes();
            boolean png=raw.length>8 && Arrays.equals(Arrays.copyOf(raw,8),
                new byte[]{(byte)137,80,78,71,13,10,26,10});
            boolean jpeg=raw.length>3 && (raw[0]&255)==255 && (raw[1]&255)==216 && (raw[2]&255)==255;
            if (!png && !jpeg) throw invalid();
            try (ImageInputStream stream=ImageIO.createImageInputStream(new ByteArrayInputStream(raw))) {
                Iterator<ImageReader> readers=ImageIO.getImageReaders(stream);
                if (!readers.hasNext()) throw invalid();
                ImageReader reader=readers.next();
                try {
                    reader.setInput(stream,true,true);
                    int width=reader.getWidth(0),height=reader.getHeight(0);
                    if (width<1 || height<1 || width>4000 || height>4000 ||
                        (long)width*height>12_000_000) throw invalid();
                    BufferedImage image=reader.read(0);
                    if (image==null) throw invalid();
                    BufferedImage sanitized=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
                    java.awt.Graphics2D graphics=sanitized.createGraphics();
                    try { graphics.drawImage(image,0,0,null); } finally { graphics.dispose(); }
                    ByteArrayOutputStream output=new ByteArrayOutputStream();
                    if (!ImageIO.write(sanitized,"png",output) || output.size()>8*1024*1024) throw invalid();
                    byte[] clean=output.toByteArray();
                    String key="order-artwork/"+orderId+"/"+UUID.randomUUID()+".png";
                    s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key)
                        .contentType("image/png").build(), RequestBody.fromBytes(clean));
                    return new PrivateAsset(orderId,bucket,key,clean.length);
                } finally { reader.dispose(); }
            }
        } catch (ApiFailure ex) { throw ex; }
        catch (java.io.IOException ex) { throw invalid(); }
        catch (software.amazon.awssdk.core.exception.SdkException ex) {
            // Never log object bytes, keys, filenames, credentials or customer contents.
            org.slf4j.LoggerFactory.getLogger(PrivateArtworkStorage.class)
                .warn("Private artwork storage API request failed: {}", ex.getClass().getSimpleName());
            throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,"ARTWORK_UNAVAILABLE",
                "Artwork storage is unavailable. Please retry later.");
        }
    }
    public byte[] read(PrivateAsset record) {
        return s3.getObjectAsBytes(GetObjectRequest.builder()
            .bucket(record.getBucket()).key(record.getObjectKey()).build()).asByteArray();
    }
    private ApiFailure invalid() {
        return new ApiFailure(HttpStatus.UNPROCESSABLE_ENTITY,"INVALID_ARTWORK",
            "Upload a JPEG or PNG under 5 MB, up to 4000 px and 12 megapixels.");
    }
}
