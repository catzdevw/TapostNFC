package ph.tapost.cards;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CardQrServiceTest {
    private final CardQrService generator=new CardQrService();
    @Test void pngQrDecodesToExactIssuedCanonicalUrl() throws Exception {
        String issued="https://cards.example.test/t/RxEjWy7rRgR8eQw-C2nF_Q";
        byte[] png=generator.png(issued);
        assertThat(png).startsWith(new byte[]{(byte)0x89,0x50,0x4e,0x47});
        var image=ImageIO.read(new ByteArrayInputStream(png));
        int w=image.getWidth(),h=image.getHeight();
        int[] pixels=image.getRGB(0,0,w,h,null,0,w);
        var bitmap=new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,pixels)));
        var decoded=new MultiFormatReader().decode(bitmap);
        assertThat(decoded.getText()).isEqualTo(issued);
        assertThat(generator.png(issued)).isEqualTo(png);
    }
}
