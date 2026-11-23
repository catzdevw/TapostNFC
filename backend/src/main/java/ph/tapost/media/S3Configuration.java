package ph.tapost.media;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration
@ConditionalOnProperty(prefix="tapost.assets",name="enabled",havingValue="true")
public class S3Configuration {
    @Bean(destroyMethod="close")
    S3Client privateS3(@Value("${tapost.assets.endpoint}") String endpoint,
        @Value("${tapost.assets.access-key}") String access,
        @Value("${tapost.assets.secret-key}") String secret,
        @Value("${tapost.assets.region:us-east-1}") String region) {
        return S3Client.builder()
            .endpointOverride(URI.create(endpoint))
            .region(Region.of(region))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(access,secret)))
            .forcePathStyle(true)
            .build();
    }
}
