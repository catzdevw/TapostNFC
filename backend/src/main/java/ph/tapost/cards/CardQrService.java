package ph.tapost.cards;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.io.ByteArrayOutputStream;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class CardQrService {
    public byte[] png(String canonicalUrl) {
        try {
            BitMatrix matrix=new QRCodeWriter().encode(canonicalUrl,BarcodeFormat.QR_CODE,480,480,
                Map.of(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M,
                       EncodeHintType.MARGIN,3,EncodeHintType.CHARACTER_SET,"UTF-8"));
            var bytes=new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix,"PNG",bytes);
            return bytes.toByteArray();
        }catch(Exception ex){throw new IllegalStateException("Cannot encode the canonical card URL",ex);}
    }
}
