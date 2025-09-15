package com.example.QRGenerator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Controller
@RequestMapping("/event")
public class QrController {
    private final ObjectMapper mapper = new ObjectMapper();

    /** Step 1: Create self-contained URL */
    @PostMapping
    @ResponseBody
    public Map<String, String> createEventUrl(@RequestBody Map<String, Object> data) throws IOException {
        String json = mapper.writeValueAsString(data);
        String encoded = Base64.getUrlEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        String url = "http://localhost:8081/event/view?data=" + URLEncoder.encode(encoded, StandardCharsets.UTF_8);

        return Collections.singletonMap("url", url);
    }

    /** Step 2: Render QR page */
    @GetMapping("/view")
    public String viewEvent(@RequestParam("data") String data, Model model) throws IOException, WriterException {
        // Decode URL + Base64
        String decodedParam = URLDecoder.decode(data, StandardCharsets.UTF_8);
        byte[] decodedBytes = Base64.getUrlDecoder().decode(decodedParam);
        String json = new String(decodedBytes, StandardCharsets.UTF_8);

        Map<String, Object> eventData = mapper.readValue(json, Map.class);

        // Generate QR including all event info
        String base64Qr = generateQrBase64(json);

        model.addAttribute("event", eventData);
        model.addAttribute("base64Qr", base64Qr);
        model.addAttribute("data", data);

        return "event-view";
    }

    /** Step 3: Return QR PNG inline */
    @GetMapping("/qr")
    @ResponseBody
    public ResponseEntity<byte[]> getQr(@RequestParam("data") String data) throws IOException, WriterException {
        String decodedParam = URLDecoder.decode(data, StandardCharsets.UTF_8);
        byte[] decodedBytes = Base64.getUrlDecoder().decode(decodedParam);
        String json = new String(decodedBytes, StandardCharsets.UTF_8);

        byte[] qrBytes = generateQrPng(json);

        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(qrBytes);
    }

    /** Step 4: Download QR PNG */
    @GetMapping("/qr-download")
    @ResponseBody
    public ResponseEntity<byte[]> downloadQr(@RequestParam("data") String data) throws IOException, WriterException {
        String decodedParam = URLDecoder.decode(data, StandardCharsets.UTF_8);
        byte[] decodedBytes = Base64.getUrlDecoder().decode(decodedParam);
        String json = new String(decodedBytes, StandardCharsets.UTF_8);

        byte[] qrBytes = generateQrPng(json);

        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=event-qr.png")
                .contentType(MediaType.IMAGE_PNG)
                .body(qrBytes);
    }

    /** Helper: QR to Base64 for inline image */
    private String generateQrBase64(String text) throws WriterException, IOException {
        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix matrix = writer.encode(text, BarcodeFormat.QR_CODE, 300, 300);
        BufferedImage image = MatrixToImageWriter.toBufferedImage(matrix);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", baos);

        return Base64.getEncoder().encodeToString(baos.toByteArray());
    }

    /** Helper: QR to byte[] for download */
    private byte[] generateQrPng(String text) throws WriterException, IOException {
        int size = 400; // QR size
        QRCodeWriter qrWriter = new QRCodeWriter();
        BitMatrix bitMatrix = qrWriter.encode(text, BarcodeFormat.QR_CODE, size, size);

        // Create buffered image with transparency
        BufferedImage qrImage = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);

        // Gradient color: top-blue to bottom-purple
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (bitMatrix.get(x, y)) {
                    // Simple vertical gradient
                    int color = blendColor(0xFF1E3A8A, 0xFF6B21A8, (float)y/size);
                    qrImage.setRGB(x, y, color);
                } else {
                    qrImage.setRGB(x, y, 0x00FFFFFF); // transparent
                }
            }
        }

        // Add center logo
        BufferedImage logo = ImageIO.read(getClass().getResourceAsStream("/static/logo.png"));
        int logoWidth = size / 5;
        int logoHeight = size / 5;
        int centerX = (size - logoWidth) / 2;
        int centerY = (size - logoHeight) / 2;
        qrImage.getGraphics().drawImage(logo, centerX, centerY, logoWidth, logoHeight, null);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(qrImage, "PNG", baos);
        return baos.toByteArray();
    }

    // Blend two colors (topColor, bottomColor) based on ratio 0-1
    private int blendColor(int topColor, int bottomColor, float ratio) {
        int a1 = (topColor >> 24) & 0xff;
        int r1 = (topColor >> 16) & 0xff;
        int g1 = (topColor >> 8) & 0xff;
        int b1 = topColor & 0xff;

        int a2 = (bottomColor >> 24) & 0xff;
        int r2 = (bottomColor >> 16) & 0xff;
        int g2 = (bottomColor >> 8) & 0xff;
        int b2 = bottomColor & 0xff;

        int a = (int)(a1*(1-ratio) + a2*ratio);
        int r = (int)(r1*(1-ratio) + r2*ratio);
        int g = (int)(g1*(1-ratio) + g2*ratio);
        int b = (int)(b1*(1-ratio) + b2*ratio);

        return (a<<24) | (r<<16) | (g<<8) | b;
    }


}