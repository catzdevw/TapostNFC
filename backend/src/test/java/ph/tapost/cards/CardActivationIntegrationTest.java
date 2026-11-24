package ph.tapost.cards;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import ph.tapost.accounts.UserAccount;
import ph.tapost.accounts.UserAccountRepository;
import ph.tapost.profiles.Profile;
import ph.tapost.profiles.ProfileRepository;
import ph.tapost.common.web.ApiFailure;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@TestPropertySource(properties={
    "tapost.cards.demo-enabled=true",
    "tapost.cards.public-base-url=http://127.0.0.1:5173"
})
class CardActivationIntegrationTest {
    @Autowired CardService cards;
    @Autowired JdbcTemplate db;
    @Autowired UserAccountRepository users;
    @Autowired ProfileRepository profiles;
    @MockitoBean CardEmailDelivery mail;

    private record Setup(String admin,String owner,CardDtos.Card card){}

    private Setup prepare(){
        String nonce=UUID.randomUUID().toString().substring(0,10);
        String adminEmail="card-admin-"+nonce+"@example.invalid";
        String ownerEmail="card-owner-"+nonce+"@example.invalid";
        UserAccount admin=new UserAccount(adminEmail,"Admin","not-used-for-login");
        admin.grantAdmin();
        users.saveAndFlush(admin);
        UserAccount owner=new UserAccount(ownerEmail,"Owner","not-used-for-login");
        owner.verifyEmail();
        users.saveAndFlush(owner);
        profiles.saveAndFlush(new Profile(owner.getId(),"owner-"+nonce,"Test Owner"));
        var batch=cards.createBatch(adminEmail,
            new CardDtos.BatchCreate("CI-ACT-"+nonce,"Local test supplier",3));
        var card=cards.register(adminEmail,new CardDtos.Register(batch.id(),true));
        for(String action:List.of("RESERVE","PRINT","ENCODE"))
            cards.provision(adminEmail,card.id(),new CardDtos.Provision(action,"verified in CI"));
        for(String type:List.of("NFC_READBACK","QR_SCAN"))
            cards.qa(adminEmail,card.id(),new CardDtos.Qa(type,true,card.canonicalUrl(),"CI assertion"));
        cards.provision(adminEmail,card.id(),new CardDtos.Provision("FINAL_PASS","both match"));
        return new Setup(adminEmail,ownerEmail,card);
    }
    private String send(Setup fixture){
        clearInvocations(mail);
        cards.invite(fixture.admin,fixture.card.id(),new CardDtos.Invite(fixture.owner));
        var capture=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(mail,times(1)).invitation(eq(fixture.owner),capture.capture(),eq(fixture.card.reference()));
        return capture.getValue();
    }

    @Test void expiredInvitationNeverActivatesAndRecordsRejection(){
        Setup fixture=prepare();
        String secret=send(fixture);
        db.update("update card_activations set expires_at=now()-interval '1 second' where card_id=?",
            fixture.card.id());
        assertThatThrownBy(()->cards.redeem(fixture.owner,secret,"ci-expired"))
            .isInstanceOf(ApiFailure.class).hasMessageContaining("invalid, expired or already used");
        assertThat(cards.detail(fixture.admin,fixture.card.id()).card().status()).isEqualTo("ASSIGNED");
        Integer rejections=db.queryForObject("select count(*) from card_activation_attempts where outcome='REDEEM_REJECTED'",
            Integer.class);
        assertThat(rejections).isGreaterThan(0);
    }
    @Test void reissueInvalidatesOldSecret(){
        Setup fixture=prepare();
        String oldSecret=send(fixture);
        String newSecret=send(fixture);
        assertThat(newSecret).isNotEqualTo(oldSecret);
        assertThatThrownBy(()->cards.redeem(fixture.owner,oldSecret,"ci-reissued"))
            .isInstanceOf(ApiFailure.class);
        var claimed=cards.redeem(fixture.owner,newSecret,"ci-reissued");
        assertThat(claimed.status()).isEqualTo("ACTIVE");
    }
    @Test void wrongOrUnverifiedRecipientCannotRedeem(){
        Setup fixture=prepare();
        String secret=send(fixture);
        String other="not-recipient-"+UUID.randomUUID()+"@example.invalid";
        UserAccount outsider=new UserAccount(other,"Other Owner","not-used-for-login");
        outsider.verifyEmail();
        users.saveAndFlush(outsider);
        assertThatThrownBy(()->cards.preview(other,secret,"ci-email-mismatch"))
            .isInstanceOf(ApiFailure.class).hasMessageContaining("Sign in using the email");
        db.update("update users set email_verified_at=null,account_status='PENDING_VERIFICATION' where email=?",fixture.owner);
        assertThatThrownBy(()->cards.redeem(fixture.owner,secret,"ci-unverified"))
            .isInstanceOf(ApiFailure.class).hasMessageContaining("Verify your account email");
        assertThat(cards.detail(fixture.admin,fixture.card.id()).card().status()).isEqualTo("ASSIGNED");
    }
    @Test void oneOfTwoConcurrentClaimsWins(){
        Setup fixture=prepare();
        String secret=send(fixture);
        ExecutorService executor=Executors.newFixedThreadPool(2);
        CountDownLatch gate=new CountDownLatch(1);
        try {
            List<Future<String>> results=new ArrayList<>();
            for(int i=0;i<2;i++){
                final int n=i;
                results.add(executor.submit(()->{
                    gate.await(10,TimeUnit.SECONDS);
                    try {return cards.redeem(fixture.owner,secret,"ci-concurrent-"+n).status();}
                    catch(ApiFailure ex){return ex.code();}
                }));
            }
            gate.countDown();
            List<String> outcomes=new ArrayList<>();
            for(Future<String> task:results)outcomes.add(task.get(30,TimeUnit.SECONDS));
            assertThat(outcomes).containsExactlyInAnyOrder("ACTIVE","INVALID_INVITATION");
            Long consumed=db.queryForObject("select count(*) from card_activations where card_id=? and consumed_at is not null",
                Long.class,fixture.card.id());
            assertThat(consumed).isEqualTo(1L);
        }catch(InterruptedException ex){
            Thread.currentThread().interrupt();
            throw new AssertionError(ex);
        }catch(ExecutionException|TimeoutException ex){throw new AssertionError(ex);}
        finally{executor.shutdownNow();}
    }
}
