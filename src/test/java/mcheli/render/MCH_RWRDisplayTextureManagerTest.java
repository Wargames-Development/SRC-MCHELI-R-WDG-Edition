package mcheli.render;

import org.junit.Test;

import java.awt.image.BufferedImage;

import static org.junit.Assert.assertEquals;

public class MCH_RWRDisplayTextureManagerTest {
    @Test public void sectorHasUniformBrightnessFromCenterToOuterEdge() {
        int size = MCH_TextureRenderUtil.TEX_SIZE;
        int[] pixels = new int[size * size];
        MCH_TextureRenderUtil.fill(pixels, 0xFF000000);
        MCH_TextureRenderUtil.fillSector(pixels, 128, 128, 90, -45, 45, 0x8000FF00);
        for (int y = -91; y <= 91; y++) {
            for (int x = -91; x <= 91; x++) {
                boolean inside = x >= Math.abs(y) && x * x + y * y <= 90 * 90;
                assertEquals(inside ? 0xFF008000 : 0xFF000000, pixels[(128 + y) * size + 128 + x]);
            }
        }
    }

    @Test public void cockpitTextureCompositesTransparentArtworkOntoBlack() {
        BufferedImage artwork = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        artwork.setRGB(0, 0, 0x00FF0000);
        artwork.setRGB(1, 0, 0x8000FF00);

        int[] pixels = MCH_RWRDisplayTextureManager.packOpaqueBackground(artwork);
        int size = MCH_TextureRenderUtil.TEX_SIZE;

        assertEquals(0xFF000000, pixels[0]);
        assertEquals(0xFF000000, pixels[(size / 2) * size + size / 4]);
        assertEquals(0xFF008000, pixels[(size / 2) * size + 3 * size / 4]);
        for (int pixel : pixels) {
            assertEquals(0xFF, pixel >>> 24);
        }
    }
}
