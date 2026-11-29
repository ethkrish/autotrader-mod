package com.example.autotrader;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public final class Hud {
    private Hud() {}

    public static void register() {
        HudRenderCallback.EVENT.register((GuiGraphics gfx, float tickDelta) -> {
            ModConfig cfg = ModConfig.get();
            if (!cfg.hudEnabled || !Bot.INSTANCE.running) return;
            var font = Minecraft.getInstance().font;
            int x = 6, y = 6;
            gfx.fill(x - 3, y - 3, x + 170, y + 44, 0x88000000);
            gfx.drawString(font, "AutoTrader", x, y, 0xFFE4B84A);
            gfx.drawString(font, "status: " + Bot.INSTANCE.status, x, y + 12, 0xFFFFFFFF);
            gfx.drawString(font, "bought: " + cfg.bought, x, y + 24, 0xFFA0FFA0);
            gfx.drawString(font, "emeralds spent: " + cfg.emeraldsSpent, x, y + 34, 0xFFA0C8FF);
        });
    }
}
