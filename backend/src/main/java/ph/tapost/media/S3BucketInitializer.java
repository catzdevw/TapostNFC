package ph.tapost.media;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Configuration
@ConditionalOnProperty(prefix="tapost.assets",name="enabled",havingValue="true")
public class S3BucketInitializer {
    @Bean
    @ConditionalOnProperty(prefix="tapost.assets",name="create-bucket",havingValue="true")
    ApplicationRunner initArtworkBucket(S3Client s3,@Value("${tapost.assets.bucket}") String bucket) {
        return args -> {
            try { s3.headBucket(b -> b.bucket(bucket)); }
            catch (S3Exception missing) {
                if (missing.statusCode() != 404) throw missing;
                s3.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            }
        };
    }
}
