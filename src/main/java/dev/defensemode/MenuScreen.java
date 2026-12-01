package dev.defensemode;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.BooleanSupplier;

public class MenuScreen extends Screen {
    private int row;

    public MenuScreen() {
        super(Text.literal("Defense Mode"));
    }

    @Override
    protected void init() {
        row = 0;
        toggle("Lock ke Player", () -> DefenseMod.lockPlayer, () -> {
            DefenseMod.lockPlayer = !DefenseMod.lockPlayer;
            if (DefenseMod.lockPlayer) DefenseMod.lockMob = false;
        });
        button("Pilih Player ▼", () -> client.setScreen(new PickScreen(this, true)));
        toggle("Lock ke Mob", () -> DefenseMod.lockMob, () -> {
            DefenseMod.lockMob = !DefenseMod.lockMob;
            if (DefenseMod.lockMob) DefenseMod.lockPlayer = false;
        });
        button("Pilih Mob ▼ (" + DefenseMod.selectedMobs.size() + ")",
                () -> client.setScreen(new PickScreen(this, false)));
        toggle("Auto Kill Mob", () -> DefenseMod.autoKill, () -> DefenseMod.autoKill = !DefenseMod.autoKill);
        toggle("Show Health Player", () -> DefenseMod.showPlayerHp,
                () -> DefenseMod.showPlayerHp = !DefenseMod.showPlayerHp);
        toggle("Show Health Mob", () -> DefenseMod.showMobHp,
                () -> DefenseMod.showMobHp = !DefenseMod.showMobHp);
        button("Tutup", this::close);
    }

    private void toggle(String label, BooleanSupplier state, Runnable flip) {
        button(label + ": " + (state.getAsBoolean() ? "ON" : "OFF"), () -> {
            flip.run();
            clearAndInit();
        });
    }

    private void button(String label, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                .dimensions(width / 2 - 100, 28 + row++ * 23, 200, 20).build());
    }

    @Override
    public void render(net.minecraft.client.gui.DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFFFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
