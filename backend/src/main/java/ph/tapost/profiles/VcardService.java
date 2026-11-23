package ph.tapost.profiles;

import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;

/** No account email, unpublished data or hidden fields are passed to this service. */
@Service
public class VcardService {
    private static String escape(String input) {
        if(input==null)return "";
        return input.replace("\\","\\\\").replace("\r\n","\n")
            .replace("\r","\n").replace("\n","\\n")
            .replace(";","\\;").replace(",","\\,");
    }
    public byte[] generate(ProfileDtos.PublicProfile p) {
        StringBuilder b=new StringBuilder("BEGIN:VCARD\r\nVERSION:3.0\r\n");
        b.append("FN:").append(escape(p.displayName())).append("\r\n");
        b.append("N:;").append(escape(p.displayName())).append(";;;\r\n");
        if(!p.professionalTitle().isBlank())b.append("TITLE:").append(escape(p.professionalTitle())).append("\r\n");
        if(!p.businessName().isBlank())b.append("ORG:").append(escape(p.businessName())).append("\r\n");
        if(!p.contactEmail().isBlank())b.append("EMAIL;TYPE=INTERNET:").append(escape(p.contactEmail())).append("\r\n");
        if(!p.phoneNumber().isBlank())b.append("TEL;TYPE=WORK:").append(escape(p.phoneNumber())).append("\r\n");
        if(!p.websiteUrl().isBlank())b.append("URL:").append(escape(p.websiteUrl())).append("\r\n");
        if(!p.address().isBlank())b.append("ADR;TYPE=WORK:;;").append(escape(p.address())).append(";;;;\r\n");
        b.append("END:VCARD\r\n");
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }
}
