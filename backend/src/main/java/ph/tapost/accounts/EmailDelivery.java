package ph.tapost.accounts;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

/** Sends real SMTP email, captured by Mailpit in local development/CI. */
@Service
public class EmailDelivery {
    private final JavaMailSender sender;
    private final String baseUrl;
    private final String from;
    public EmailDelivery(JavaMailSender sender,
        @Value("${tapost.public-base-url}") String baseUrl,
        @Value("${tapost.mail-from}") String from) {
        this.sender=sender; this.baseUrl=baseUrl.replaceAll("/+$",""); this.from=from;
    }
    public void send(String to,String purpose,String rawToken) {
        boolean verify=purpose.equals("VERIFY_EMAIL");
        String target=verify?"/verify-email":"/reset-password";
        String url=UriComponentsBuilder.fromUriString(baseUrl+target)
            .queryParam("token",rawToken).build().encode().toUriString();
        SimpleMailMessage mail=new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(to);
        mail.setSubject(verify?"Verify your StraightUp email":"Reset your StraightUp password");
        mail.setText("Open this StraightUp link to "+(verify?"verify your email":"reset your password")+":\n\n"+
            url+"\n\nIf you did not request this, you can ignore the message. Never share this link.");
        sender.send(mail);
    }
}
