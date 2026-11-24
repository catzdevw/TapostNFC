package ph.tapost.cards;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import ph.tapost.accounts.UserAccount;
import ph.tapost.accounts.UserAccountRepository;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties={
    "tapost.cards.demo-enabled=true",
    "tapost.cards.public-base-url=http://127.0.0.1:5173"
})
class CardIdentityIntegrationTest {
    @Autowired UserAccountRepository users;
    @Autowired CardService cards;
    @Autowired JdbcTemplate db;

    @Test
    @Transactional
    void identitiesAreRandomUniqueImmutableAndBatchBound() {
        String email="identity-test-"+UUID.randomUUID()+"@example.invalid";
        UserAccount admin=new UserAccount(email,"Test Admin","irrelevant-hash");
        admin.grantAdmin();
        users.saveAndFlush(admin);
        var batch=cards.createBatch(email,new CardDtos.BatchCreate(
            "CI-"+UUID.randomUUID().toString().substring(0,10),"CI Supplier",3));
        var ids=new HashSet<UUID>();
        var urls=new HashSet<String>();
        for(int i=0;i<3;i++){
            var card=cards.register(email,new CardDtos.Register(batch.id(),true));
            assertThat(ids.add(card.id())).isTrue();
            assertThat(urls.add(card.canonicalUrl())).isTrue();
            assertThat(card.status()).isEqualTo("IN_STOCK");
            assertThat(card.canonicalUrl()).startsWith("http://127.0.0.1:5173/t/");
        }
        assertThatThrownBy(() -> cards.register(email,new CardDtos.Register(batch.id(),true)))
            .isInstanceOf(ph.tapost.common.web.ApiFailure.class)
            .hasMessageContaining("No unregistered blanks");
        UUID first=ids.iterator().next();
        assertThatThrownBy(() -> db.update(
            "update cards set canonical_url=? where id=?","https://attacker.invalid/t/other",first))
            .isInstanceOf(DataAccessException.class);
    }

    @Test void domainPolicyRejectsNonLocalHttpAndOversizedNdef() {
        var fakeEnv=new org.springframework.mock.env.MockEnvironment();
        var external=new CardUrlPolicy("http://public.example.com",true,"",fakeEnv);
        assertThatThrownBy(() -> external.canonical("abcdefghijklmnopqrstuv"))
            .isInstanceOf(ph.tapost.common.web.ApiFailure.class);
        var unapproved=new CardUrlPolicy("https://unapproved.example.com",true,"",fakeEnv);
        assertThatThrownBy(() -> unapproved.canonical("abcdefghijklmnopqrstuv"))
            .isInstanceOf(ph.tapost.common.web.ApiFailure.class);
        var overlyLong=new CardUrlPolicy("https://"+("x".repeat(125))+".example.com",true,("x".repeat(125))+".example.com",fakeEnv);
        assertThatThrownBy(() -> overlyLong.canonical("abcdefghijklmnopqrstuv"))
            .isInstanceOf(ph.tapost.common.web.ApiFailure.class);
        var productionEnv=new org.springframework.mock.env.MockEnvironment();
        productionEnv.setActiveProfiles("prod");
        var prod=new CardUrlPolicy("https://cards.example.com",true,"cards.example.com",productionEnv);
        assertThatThrownBy(() -> prod.requireDemo()).isInstanceOf(ph.tapost.common.web.ApiFailure.class);
    }
}
