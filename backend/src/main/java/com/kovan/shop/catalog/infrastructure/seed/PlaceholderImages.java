package com.kovan.shop.catalog.infrastructure.seed;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Placeholder product pictures for the local seed, drawn in code so that no binary file is committed: a square PNG in
 * the category's colour with a honeycomb cell in the middle. Each further picture of a product is a little lighter, so
 * the gallery shows which one is the cover.
 */
final class PlaceholderImages {

    static final int SIZE = 800;

    private static final Map<String, Color> TINTS = Map.of(
            "bal", new Color(0xE0, 0xA0, 0x30),
            "polen", new Color(0xF2, 0xC9, 0x4C),
            "propolis", new Color(0x8A, 0x55, 0x2E));

    private static final Color DEFAULT_TINT = new Color(0xB8, 0xA9, 0x8F);

    private PlaceholderImages() {}

    /**
     * @param categorySlug picks the colour; an unknown slug gets a neutral one
     * @param position 0 for the cover; later pictures are lighter
     */
    static byte[] png(String categorySlug, int position) {
        Color base = lighter(TINTS.getOrDefault(categorySlug, DEFAULT_TINT), 0.12 * position);
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(base);
            graphics.fillRect(0, 0, SIZE, SIZE);
            Polygon cell = hexagon(SIZE / 2, SIZE / 2, SIZE / 4);
            graphics.setColor(lighter(base, 0.25));
            graphics.fillPolygon(cell);
            graphics.setColor(base.darker());
            graphics.setStroke(new BasicStroke(SIZE / 40f));
            graphics.drawPolygon(cell);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image, "png", out)) {
                throw new IllegalStateException("No PNG writer available");
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not encode a placeholder image", ex);
        }
        return out.toByteArray();
    }

    /** A regular hexagon with a vertex at the top, like a honeycomb cell standing upright. */
    private static Polygon hexagon(int centerX, int centerY, int radius) {
        Polygon polygon = new Polygon();
        for (int corner = 0; corner < 6; corner++) {
            double angle = Math.toRadians(60.0 * corner - 90);
            polygon.addPoint((int) Math.round(centerX + radius * Math.cos(angle)), (int)
                    Math.round(centerY + radius * Math.sin(angle)));
        }
        return polygon;
    }

    /** Moves {@code color} towards white by {@code amount} (0 to 1). */
    private static Color lighter(Color color, double amount) {
        double share = Math.min(1, Math.max(0, amount));
        return new Color(
                towardsWhite(color.getRed(), share),
                towardsWhite(color.getGreen(), share),
                towardsWhite(color.getBlue(), share));
    }

    private static int towardsWhite(int channel, double share) {
        return (int) Math.round(channel + (255 - channel) * share);
    }
}
