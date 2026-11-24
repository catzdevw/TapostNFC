package ph.tapost.profiles;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ProfileShareControllerTest {
    @Test void publishedPageRendersOnlyPublicProjectionAndEscapesMarkup(){
        var p=new ProfileDtos.PublicProfile(UUID.randomUUID(),"alex-test",
            "A&B <Alex>","Founder & CTO","Example Company",
            "Building <useful> things","", "", "https://example.org", "",
            null,List.of(new ProfileDtos.LinkPublic("SOCIAL","Connect <now>",
                "https://example.org/?a=1&b=2")));
        var html=ProfileShareController.render(p,"https://owned.example.org");
        assertThat(html).contains("A&amp;B &lt;Alex&gt;")
            .contains("og:title").contains("og:description")
            .contains("<meta name=\"twitter:card\"")
            .contains("https://owned.example.org/p/alex-test")
            .contains("https://example.org/?a=1&amp;b=2")
            .contains("Connect &lt;now&gt;")
            .doesNotContain("PRIVATE_LOGIN_EMAIL")
            .doesNotContain("<Alex>")
            .doesNotContain("<useful>");
        assertThat(html).contains("Save contact");
    }
    @Test void unavailableProfileSharesNeutralNoindexMetadata(){
        assertThat(ProfileShareController.unavailable())
            .contains("noindex,nofollow").contains("Profile unavailable")
            .doesNotContain("PRIVATE_LOGIN_EMAIL");
    }
}
