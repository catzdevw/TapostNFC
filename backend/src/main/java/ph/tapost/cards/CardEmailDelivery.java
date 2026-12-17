package ph.tapost.cards;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class CardEmailDelivery {
    private final JavaMailSender sender;
    private final String from;
    private final String base;
    public CardEmailDelivery(JavaMailSender sender,@Value("${tapost.mail-from}") String from,
        @Value("${tapost.public-base-url}") String base) {
        this.sender=sender;this.from=from;this.base=base.replaceAll("/+$","");
    }
    public void invitation(String recipient,String rawSecret,String reference){
        String url=UriComponentsBuilder.fromUriString(base+"/activate")
            .queryParam("token",rawSecret).build().encode().toUriString();
        SimpleMailMessage mail=new SimpleMailMessage();
        mail.setFrom(from);mail.setTo(recipient);
        mail.setSubject("Activate your StraightUp card "+reference);
        mail.setText("You have been invited to activate StraightUp card "+reference+
            ". Sign in using this email address, verify it, and explicitly confirm ownership.\n\n"+
            url+"\n\nThe invitation is single-use and expires. Scanning the NFC card never activates ownership. "+
            "If unexpected, ignore this email.");
        sender.send(mail);
    }
}
