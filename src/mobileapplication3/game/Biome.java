// SPDX-License-Identifier: GPL-3.0-or-later

package mobileapplication3.game;

import mobileapplication3.platform.Mathh;
import mobileapplication3.platform.ui.Graphics;
import mobileapplication3.ui.GraphicsUtils;

/**
 * Endless mode biomes: night, day and volcano.
 * The biome changes every {@link #BIOME_POINTS_PERIOD} points with a smooth cross-fade
 * between the old and new biome colors. Each biome has its own parallax background
 * (stars & moon, soft sun & clouds, lava glow & volcanoes).
 *
 * @author vipaol
 */
public class Biome {
    public static final int BIOME_NIGHT = 0;
    public static final int BIOME_DAY = 1;
    public static final int BIOME_VOLCANO = 2;
    public static final int BIOME_COUNT = 3;

    /** points needed for the next biome switch */
    public static final int BIOME_POINTS_PERIOD = 100;
    /** cross-fade duration between biomes, ms */
    public static final int TRANSITION_MS = 8000;

    private static final String[] NAMES = {"NIGHT", "DAY", "VOLCANO"};

    // sky gradient top/bottom colors per biome
    private static final int[] SKY_TOP = {0x05071e, 0x6eaad0, 0x1c0505};
    private static final int[] SKY_BOTTOM = {0x141b3f, 0xc9dcea, 0x691308};
    // landscape (ground lines) color per biome
    private static final int[] LANDSCAPE = {0x4444ff, 0x2f7d32, 0xff6633};
    // bodies color per biome
    private static final int[] BODIES = {0xffffff, 0x39424f, 0xffd9a0};
    // barrier color per biome
    private static final int[] BARRIER = {0xFF3333, 0xb35a00, 0xffee66};

    // deterministic star field
    private static final int STARS = 60;
    private static final int STAR_SPREAD_X = 1200;
    private static final int STAR_SPREAD_Y = 1000;
    private static final int[] starX = new int[STARS];
    private static final int[] starY = new int[STARS];
    private static final int[] starPhase = new int[STARS];

    static {
        int seed = 20251209;
        for (int i = 0; i < STARS; i++) {
            seed = (seed * 1103515245 + 12345) & 0x7fffffff;
            starX[i] = seed % STAR_SPREAD_X;
            seed = (seed * 1103515245 + 12345) & 0x7fffffff;
            starY[i] = seed % STAR_SPREAD_Y;
            seed = (seed * 1103515245 + 12345) & 0x7fffffff;
            starPhase[i] = seed % 1000;
        }
    }

    /**
     * Applies the biome's palette to the world, cross-fading from the previous palette
     * during a transition.
     */
    public static void applyColors(GraphicsWorld w, int prevBiome, int biome, int fadeK) {
        w.currColBg = blend(SKY_BOTTOM[prevBiome], SKY_BOTTOM[biome], fadeK);
        w.colBg = SKY_BOTTOM[biome];
        w.currColLandscape = blend(LANDSCAPE[prevBiome], LANDSCAPE[biome], fadeK);
        w.colLandscape = LANDSCAPE[biome];
        w.currColBodies = blend(BODIES[prevBiome], BODIES[biome], fadeK);
        w.colBodies = BODIES[biome];
        w.currColBarrier = blend(BARRIER[prevBiome], BARRIER[biome], fadeK);
        w.colBarrier = BARRIER[biome];
    }

    public static int getLandscapeColor(int biome) {
        return LANDSCAPE[biome];
    }

    public static String getName(int biome) {
        return NAMES[Mathh.constrain(0, biome, BIOME_COUNT - 1)];
    }

    /**
     * Draws the biome background (sky gradient + parallax scenery).
     * During a biome change, the old biome is drawn first and the new one fades in over it.
     *
     * @param k      cross-fade progress of the current biome (0..1000), 1000 = fully visible
     * @param carX   car position in world coordinates (for parallax scrolling)
     * @param scW    screen width
     * @param scH    screen height
     * @param horizonPx y of the ground horizon on the screen
     */
    public static void drawBackground(Graphics g, int biome, int k, long time, int carX, int scW, int scH, int horizonPx) {
        if (horizonPx < 0) {
            horizonPx = 0;
        } else if (horizonPx > scH) {
            horizonPx = scH;
        }

        drawSkyGradient(g, biome, k, scW, scH, horizonPx);

        switch (biome) {
            case BIOME_NIGHT:
                drawNightScenery(g, k, time, carX, scW, scH, horizonPx);
                break;
            case BIOME_DAY:
                drawDayScenery(g, k, time, carX, scW, scH, horizonPx);
                break;
            case BIOME_VOLCANO:
                drawVolcanoScenery(g, k, time, carX, scW, scH, horizonPx);
                break;
        }
    }

    private static void drawSkyGradient(Graphics g, int biome, int k, int scW, int scH, int horizonPx) {
        int top = blendToBlack(SKY_TOP[biome], k);
        int bottom = blendToBlack(SKY_BOTTOM[biome], k);
        int bands = Math.min(16, Math.max(1, horizonPx / 12));
        for (int i = 0; i < bands; i++) {
            int c = blend(top, bottom, (i + 1) * 1000 / bands);
            g.setColor(c);
            int yFrom = horizonPx * i / bands;
            int yTo = Math.max(horizonPx * (i + 1) / bands, yFrom + 1);
            g.fillRect(0, yFrom, scW, yTo - yFrom);
        }
    }

    // ---- NIGHT: stars and a moon ----
    private static void drawNightScenery(Graphics g, int k, long time, int carX, int scW, int scH, int horizonPx) {
        int cellW = Math.max(1, scW + STAR_SPREAD_X);
        int cellH = Math.max(1, Math.min(horizonPx, STAR_SPREAD_Y));
        int xOff = mod(carX / 8, cellW);
        int yOff = mod(carX / 40, cellH);

        for (int cx = -1; cx <= 1; cx++) {
            for (int cy = -1; cy <= 1; cy++) {
                int baseX = cx * cellW - xOff;
                int baseY = cy * cellH - yOff;
                for (int i = 0; i < STARS; i++) {
                    int sx = baseX + starX[i];
                    int sy = baseY + starY[i] * cellH / STAR_SPREAD_Y;
                    if (sx < 0 || sx >= scW || sy < 0 || sy >= horizonPx) {
                        continue;
                    }
                    int twinkle = 700 + 300 * Mathh.sin((int) ((time / 8 + starPhase[i] * 4) % 1000));
                    int alpha = k * twinkle / 1000;
                    if (alpha < 20) {
                        continue;
                    }
                    int size = (starPhase[i] % 3 == 0) ? 2 : 1;
                    g.setColor(GraphicsUtils.dimColor(0xcdd8ff, alpha * 100 / 1000));
                    g.fillRect(sx, sy, size, size);
                }
            }
        }

        // moon with slow parallax
        int r = Math.max(12, scH / 10);
        int mx = scW - r - scW / 8 - mod(carX / 16, scW * 4) / 4;
        int my = Math.max(r, horizonPx / 4) - r / 2;
        g.setColor(GraphicsUtils.dimColor(0xe8ecff, k * 100 / 1000));
        g.fillArc(mx - r, my - r, r * 2, r * 2, 0, 360);
        // crescent shadow
        g.setColor(GraphicsUtils.dimColor(blendToBlack(SKY_TOP[BIOME_NIGHT], k), 100));
        g.fillArc(mx - r + r * 3 / 5, my - r - r / 6, r * 2, r * 2, 0, 360);
    }

    // ---- DAY: soft sun and clouds ----
    private static void drawDayScenery(Graphics g, int k, long time, int carX, int scW, int scH, int horizonPx) {
        // soft (not too bright) sun
        int r = Math.max(14, scH / 9);
        int mx = scW / 5 - r / 2;
        int my = Math.max(r, horizonPx / 4) - r / 3;
        g.setColor(GraphicsUtils.dimColor(0xfff3c4, k * 60 / 1000));
        g.fillArc(mx - r - r / 3, my - r - r / 3, (r + r / 3) * 2, (r + r / 3) * 2, 0, 360);
        g.setColor(GraphicsUtils.dimColor(0xffedb0, k * 100 / 1000));
        g.fillArc(mx - r, my - r, r * 2, r * 2, 0, 360);

        // drifting clouds (two parallax layers)
        drawCloudLayer(g, k, carX / 24, scW, horizonPx, 0xdfe9f2, 5, 3, 60);
        drawCloudLayer(g, k, carX / 14, scW, horizonPx, 0xcfdce8, 3, 5, 100);
    }

    private static void drawCloudLayer(Graphics g, int k, int scroll, int scW, int horizonPx, int color, int cells, int perCell, int alphaPct) {
        int cellW = Math.max(1, scW / cells);
        int off = mod(scroll, cellW);
        int cloudColor = GraphicsUtils.dimColor(color, k * alphaPct / 1000);
        for (int ci = -1; ci <= cells; ci++) {
            for (int j = 0; j < perCell; j++) {
                int hash = Math.abs((ci * 73 + j * 151) * 2654435761L);
                int cx = ci * cellW - off + hash % cellW;
                int cy = (hash >> 8) % Math.max(1, horizonPx * 2 / 5);
                int cw = cellW / 3 + (hash >> 16) % (cellW / 3);
                int ch = Math.max(4, cw / 5);
                if (cx + cw < 0 || cx > scW) {
                    continue;
                }
                g.setColor(cloudColor);
                g.fillArc(cx, cy, cw, ch * 2, 0, 360);
                g.fillArc(cx + cw / 4, cy - ch / 2, cw / 2, ch * 2, 0, 360);
            }
        }
    }

    // ---- VOLCANO: glowing sky, volcanoes and lava sparks ----
    private static void drawVolcanoScenery(Graphics g, int k, long time, int carX, int scW, int scH, int horizonPx) {
        // distant volcano silhouettes
        int baseY = horizonPx;
        int h1 = Math.max(scH / 6, horizonPx / 3);
        int h2 = Math.max(scH / 8, horizonPx / 4);
        int silhColor = GraphicsUtils.dimColor(blendToBlack(0x2a0808, k), 100);
        int glowColor = GraphicsUtils.dimColor(blendToBlack(0xff5a1e, k), 90);

        int vx1 = scW * 3 / 4 - mod(carX / 12, scW * 2) / 2;
        drawMountain(g, vx1, baseY, h1, silhColor, glowColor, k, time);

        int vx2 = scW / 4 - mod(carX / 20, scW * 2) / 2;
        drawMountain(g, vx2, baseY, h2, silhColor, glowColor, k, time);

        // rising lava sparks
        int sparkCount = 14;
        for (int i = 0; i < sparkCount; i++) {
            int period = 2600 + (i * 733) % 1800;
            int phase = (int) ((time + i * 911L) % period);
            int py = baseY - phase * baseY / period;
            int px = (scW / (sparkCount + 1)) * (i + 1) + Mathh.sin(i * 137 + phase / 4) / 40;
            int alpha = k * (period - phase) / period / 1000 * 200;
            if (alpha < 10) {
                continue;
            }
            g.setColor(GraphicsUtils.dimColor((i % 3 == 0) ? 0xffcc33 : 0xff6622, alpha * 100 / 1000));
            g.fillRect(px, py, 2, 2);
        }
    }

    private static void drawMountain(Graphics g, int centerX, int baseY, int h, int silhColor, int glowColor, int k, long time) {
        int halfW = h * 4 / 3;
        int topY = baseY - h;
        // silhouette
        g.setColor(silhColor);
        g.fillTriangle(centerX - halfW, baseY, centerX + halfW, baseY, centerX, topY);
        // crater glow (pulsating)
        int pulse = 700 + 300 * Mathh.sin((int) (time / 6 % 1000));
        int crW = Math.max(6, halfW / 6);
        g.setColor(GraphicsUtils.dimColor(glowColor, k * pulse / 1000 / 100));
        g.fillArc(centerX - crW / 2, topY - crW / 4, crW, crW / 2, 0, 360);
        // lava streams down the slope
        g.setColor(GraphicsUtils.dimColor(glowColor, k * 60 / 1000));
        g.drawLine(centerX - crW / 4, topY, centerX - halfW / 3, baseY, Math.max(1, crW / 8), 1000, true, false);
        g.drawLine(centerX + crW / 4, topY, centerX + halfW / 4, baseY, Math.max(1, crW / 8), 1000, true, false);
    }

    // ---- helpers ----
    private static int blend(int c1, int c2, int k) {
        return GraphicsUtils.blendColor(c1, c2, Mathh.constrain(0, k, 1000), 1000);
    }

    private static int blendToBlack(int c, int k) {
        return GraphicsUtils.dimColor(c, Mathh.constrain(0, k, 1000) * 100 / 1000);
    }

    private static int mod(int a, int m) {
        int r = a % m;
        return r < 0 ? r + m : r;
    }
}
