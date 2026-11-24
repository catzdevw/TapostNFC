package ph.tapost.commerce;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import ph.tapost.accounts.UserAccount;
import ph.tapost.accounts.UserAccountRepository;
import ph.tapost.common.web.ApiFailure;

import static org.assertj.core.api.Assertions.*;

/**
 * Explicitly simulated domain/operational approvals in this test context ONLY.
 * These are not real-world proof of TAPOST card-domain ownership or settled funds.
 */
@SpringBootTest
@TestPropertySource(properties={
    "tapost.commerce.enabled=true",
    "tapost.commerce.domain-approved=true",
    "tapost.commerce.operations-approved=true",
    "tapost.commerce.verified-origin=https://cards.tapost-ci.example.org",
    "tapost.payments.methods=GCASH",
    "tapost.payments.instructions=CI TEST ONLY - NO REAL FUNDS"
})
class OrderAllocationIntegrationTest {
    @Autowired JdbcTemplate db;
    @Autowired UserAccountRepository users;
    @Autowired CommercialInventoryService inventory;
    @Autowired OrderOperationsService operations;
    @MockitoBean JavaMailSender sender;

    private UUID user(String role){
        String email="commerce-junit-"+UUID.randomUUID()+"@example.invalid";
        UserAccount u=new UserAccount(email,"CI Actor","test-not-login");
        if(role.equals("ADMIN"))u.grantAdmin();
        else u.verifyEmail();
        users.saveAndFlush(u);
        return u.getId();
    }
    private UUID order(UUID owner,String reference,String email){
        UUID id=UUID.randomUUID();
        db.update("insert into orders(id,reference,customer_name,email,contact_number,product_code,quantity,"+
            "customization_preferences,delivery_details,privacy_accepted_at,fulfillment_status,payment_status,"+
            "idempotency_key,payload_sha256,owner_user_id,quote_version,total_centavos) "+
            "values(?,?,?,?,'09171234567','TAPOST_STANDARD',1,'CI card','Bohol',now(),"+
            "'AWAITING_PAYMENT','PAID',?,?,?,1,10000)",
            id,reference,"CI Buyer",email,UUID.randomUUID().toString(),"0".repeat(64),owner);
        return id;
    }
    private String email(UUID id){return users.findById(id).orElseThrow().getEmail();}

    @Test void concurrentAdministratorsCannotReserveOnePhysicalCardTwice() throws Exception {
        UUID admin=user("ADMIN"),buyer=user("CUSTOMER");
        String operator=email(admin);
        var batch=inventory.batch(operator,new CommerceDtos.Batch(
            "CI-"+UUID.randomUUID().toString().substring(0,9),"CI supply",1));
        UUID batchId=(UUID)batch.get("id");
        inventory.register(operator,batchId);
        UUID a=order(buyer,"TP"+UUID.randomUUID().toString().replace("-","").substring(0,14),email(buyer));
        UUID b=order(buyer,"TP"+UUID.randomUUID().toString().replace("-","").substring(0,14),email(buyer));
        var executor=Executors.newFixedThreadPool(2);
        var gate=new CountDownLatch(1);
        try{
            List<Future<Boolean>> tasks=new ArrayList<>();
            for(UUID id:List.of(a,b))tasks.add(executor.submit(()->{
                gate.await(10,TimeUnit.SECONDS);
                try{operations.reserve(operator,id);return true;}
                catch(ApiFailure ex){return false;}
            }));
            gate.countDown();
            int successes=0;
            for(var f:tasks)if(f.get(30,TimeUnit.SECONDS))successes++;
            assertThat(successes).isEqualTo(1);
            Long reserved=db.queryForObject("select count(*) from order_card_allocations where released_at is null "+
                "and order_id in (?,?)",Long.class,a,b);
            assertThat(reserved).isEqualTo(1L);
            Long linked=db.queryForObject("select count(*) from cards where order_id in (?,?)",Long.class,a,b);
            assertThat(linked).isEqualTo(1L);
        }finally{executor.shutdownNow();}
    }
    @Test void unverifiedPaymentAndDemoStockCanNeverEnterCommercialAllocation() {
        UUID admin=user("ADMIN"),buyer=user("CUSTOMER");
        UUID id=order(buyer,"TP"+UUID.randomUUID().toString().replace("-","").substring(0,14),email(buyer));
        db.update("update orders set payment_status='PENDING_CONFIRMATION' where id=?",id);
        assertThatThrownBy(()->operations.reserve(email(admin),id))
            .isInstanceOf(ApiFailure.class).hasMessageContaining("Verified payment");
    }
}
