package com.campus.sample.config;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;

public final class WatermarkUtil {
    private WatermarkUtil() {}

    public static byte[] stamp(String base64Image, List<String> lines) throws Exception {
        BufferedImage image = decode(base64Image);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int lineH = 20;
            int boxW = 380;
            int boxH = lines.size() * lineH + 16;
            int x = Math.max(8, image.getWidth() - boxW - 12);
            int y = Math.max(8, image.getHeight() - boxH - 12);
            g.setColor(new Color(255, 255, 255, 225));
            g.fillRect(x, y, boxW, boxH);
            g.setColor(new Color(210, 214, 220));
            g.drawRect(x, y, boxW, boxH);
            g.setFont(new Font("Microsoft YaHei", Font.PLAIN, 13));
            g.setColor(new Color(31, 35, 41));
            for (int i = 0; i < lines.size(); i++) {
                g.drawString(lines.get(i), x + 8, y + 18 + i * lineH);
            }
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }

    private static BufferedImage decode(String base64Image) throws Exception {
        if (base64Image != null && base64Image.contains(",")) {
            base64Image = base64Image.substring(base64Image.indexOf(",") + 1);
        }
        if (base64Image != null && !base64Image.isBlank()) {
            try {
                byte[] bytes = Base64.getDecoder().decode(base64Image.trim());
                BufferedImage img = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
                if (img != null) return img;
            } catch (Exception ignored) {
                // 演示场景下无效图片降级为水印凭证图
            }
        }
        return new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB);
    }
}
