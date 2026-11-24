package ph.tapost.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import ph.tapost.commerce.CommercialIssuancePolicy;

import static org.assertj.core.api.Assertions.*;

class ProductionRequirementsTest {
    @Test void rejectsTestOriginsAndInsecureAddresses(){
        for(String raw:new String[]{"","http://cards.real-company.ph","https://localhost",
            "https://127.0.0.1","https://cards.example.com","https://cards.tapost-ci.example.org",
            "https://company.ph/p","https://user:secret@company.ph",
            "https://company.ph:8443","https://company.ph/?redirect=bad"}){
            assertThat(ProductionRequirements.publicHttpsOrigin(raw)).as(raw).isFalse();
        }
    }
    @Test void permitsOnlyWellFormedPotentialHttpsOrigins(){
        assertThat(ProductionRequirements.publicHttpsOrigin("https://cards.company.ph")).isTrue();
        assertThat(ProductionRequirements.publicHttpsOrigin("https://cards.company.ph/")).isTrue();
        // Syntax validation is NOT proof of real domain ownership.
    }
    private static MockEnvironment simulatedValid(){
        var env=new MockEnvironment();
        env.setProperty("tapost.public-base-url","https://cards.company.ph");
        env.setProperty("server.servlet.session.cookie.secure","true");
        env.setProperty("spring.mail.properties.mail.smtp.auth","true");
        env.setProperty("spring.mail.properties.mail.smtp.starttls.enable","true");
        env.setProperty("tapost.mail-from","mail@company.ph");
        env.setProperty("spring.mail.host","smtp.company.ph");
        env.setProperty("spring.mail.username","apikey");
        env.setProperty("spring.mail.password",java.util.UUID.randomUUID().toString()+java.util.UUID.randomUUID().toString());
        env.setProperty("tapost.assets.enabled","true");
        env.setProperty("tapost.assets.create-bucket","false");
        env.setProperty("tapost.assets.endpoint","https://storage.company.ph");
        env.setProperty("tapost.assets.access-key",java.util.UUID.randomUUID().toString());
        env.setProperty("tapost.assets.secret-key",java.util.UUID.randomUUID().toString());
        env.setProperty("tapost.rate-limit.pepper","this-is-a-test-secret-at-least-32-chars");
        env.setProperty("tapost.cards.demo-enabled","false");
        env.setProperty("spring.datasource.url","jdbc:postgresql://db.company.ph:5432/tapost?sslmode=verify-full");
        env.setProperty("spring.datasource.username","db-user");
        env.setProperty("spring.datasource.password",java.util.UUID.randomUUID().toString()+java.util.UUID.randomUUID().toString());
        return env;
    }
    @Test void productionStartupGuardRequiresAllCriticalSettings(){
        MockEnvironment valid=simulatedValid();
        assertThatCode(()->new ProductionRequirements(valid).afterPropertiesSet()).doesNotThrowAnyException();
        String[] keys={"server.servlet.session.cookie.secure",
            "spring.mail.properties.mail.smtp.auth",
            "spring.mail.properties.mail.smtp.starttls.enable",
            "tapost.assets.enabled","tapost.assets.create-bucket",
            "tapost.assets.endpoint","tapost.rate-limit.pepper",
            "tapost.cards.demo-enabled","spring.datasource.url",
            "spring.datasource.password","spring.mail.password","spring.mail.host"};
        String[] bad={"false","false","false","false","true",
            "http://localhost:9090","weak","true",
            "jdbc:postgresql://db.company.ph:5432/tapost?sslmode=disable",
            "REPLACE_WITH_PASSWORD","placeholder-secret","localhost"};
        for(int i=0;i<keys.length;i++){
            MockEnvironment env=simulatedValid();
            env.setProperty(keys[i],bad[i]);
            assertThatThrownBy(()->new ProductionRequirements(env).afterPropertiesSet())
                .as(keys[i]).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("production configuration blocked");
        }
    }
    @Test void commercialIssuanceNotEnabledByValidProductionInfrastructure(){
        var blocked=new CommercialIssuancePolicy(false,false,false,"https://cards.company.ph");
        assertThatThrownBy(blocked::require).hasMessageContaining("Commercial issuance requires");
        var testHost=new CommercialIssuancePolicy(true,true,true,"http://127.0.0.1");
        assertThatThrownBy(testHost::require).hasMessageContaining("verified permanent HTTPS");
        var sampleHost=new CommercialIssuancePolicy(true,true,true,"https://cards.tapost-ci.example.org");
        assertThatThrownBy(sampleHost::require).hasMessageContaining("verified permanent HTTPS");
    }
}
