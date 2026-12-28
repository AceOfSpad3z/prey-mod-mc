package com.example.prey;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public class PreyHudClient implements ClientModInitializer {
    public static volatile boolean ACTIVE = false;
    public static volatile int CURRENT_TICK = 0;

    private static final String[] ARROWS = { "◀", "▲", "▶", "⬆", "▶", "◀", "⬆", "▲" };
    private static final int[] COLORS = {
        0xFF55FFFF, // LEFT (cyan)
        0xFFFFFF55, // MIDDLE (yellow)
        0xFFFF55FF, // RIGHT (magenta)
        0xFF55FF55, // JUMP (green)
        0xFFFF55FF,
        0xFF55FFFF,
        0xFF55FF55,
        0xFFFFFF55
    };

    @Override
    public void onInitializeClient() {
        HudRenderCallback.EVENT.register((guiGraphics, tickDelta) -> {
            if (!ACTIVE) return;
            renderArrowBar(guiGraphics);
        });
    }

    private void renderArrowBar(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        int width = g.guiWidth();
        int barW = 200;
        int startX = (width - barW) / 2;
        int y = 24;

        // Dark background bar
        g.fill(startX - 4, y - 4, startX + barW + 4, y + 18, 0xAA000000);
        // Hit zone line on the left
        int hitX = startX + 26;
        g.fill(hitX - 1, y - 4, hitX + 2, y + 18, 0xFFFFFFFF);

        int[] beats = Chase.BEATS;
        int now = CURRENT_TICK;
        for (int i = 0; i < beats.length; i++) {
            int dt = beats[i] - now;
            if (dt < -6 || dt > 50) continue;

            int x = hitX + (int) (dt * 3.4f);
            if (x < startX || x > startX + barW - 8) continue;

            String arrow = ARROWS[i % ARROWS.length];
            int color = COLORS[i % COLORS.length];
            g.drawString(mc.font, arrow, x, y + 3, color, true);
        }
    }
}
