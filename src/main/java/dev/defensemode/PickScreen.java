package dev.defensemode;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.*;

/** Daftar dropdown: player (pilih satu) atau mob (bisa dicentang banyak). */
public class PickScreen extends Screen {
    private final Screen parent;
    private final boolean players;
    private int offset;

    private record Item(String label, Runnable pick) {}

    public PickScreen(Screen parent, boolean players) {
        super(Text.literal(players ? "Pilih 1 Player (online)" : "Centang Mob"));
        this.parent = parent;
        this.players = players;
    }

    private List<Item> items() {
        List<Item> list = new ArrayList<>();
        if (players) {
            for (var entry : client.getNetworkHandler().getPlayerList()) {
                UUID id = entry.getProfile().id();
                if (id.equals(client.player.getUuid())) continue;
                String mark = id.equals(DefenseMod.targetPlayer) ? "(●) " : "( ) ";
                list.add(new Item(mark + entry.getProfile().name(),
                        () -> DefenseMod.targetPlayer = id.equals(DefenseMod.targetPlayer) ? null : id));
            }
        } else {
            for (EntityType<?> type : Registries.ENTITY_TYPE) {
                boolean mob = type.getSpawnGroup() != SpawnGroup.MISC || type == EntityType.VILLAGER
                        || type == EntityType.IRON_GOLEM || type == EntityType.SNOW_GOLEM;
                if (!mob) continue;
                String mark = DefenseMod.selectedMobs.contains(type) ? "[x] " : "[ ] ";
                list.add(new Item(mark + type.getName().getString(), () -> {
                    if (!DefenseMod.selectedMobs.remove(type)) DefenseMod.selectedMobs.add(type);
                }));
            }
        }
        list.sort(Comparator.comparing(i -> i.label().substring(4)));
        return list;
    }

    private int rows() {
        return Math.max(1, (height - 70) / 22);
    }

    @Override
    protected void init() {
        List<Item> list = items();
        offset = Math.max(0, Math.min(offset, list.size() - rows()));
        for (int i = 0; i < rows() && offset + i < list.size(); i++) {
            Item item = list.get(offset + i);
            addDrawableChild(ButtonWidget.builder(Text.literal(item.label()), b -> {
                item.pick().run();
                clearAndInit();
            }).dimensions(width / 2 - 100, 28 + i * 22, 200, 20).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Kembali"), b -> close())
                .dimensions(width / 2 - 100, height - 28, 200, 20).build());
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        offset -= (int) Math.signum(vertical) * 3;
        clearAndInit();
        return true;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFFFF);
        if (players && items().isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer, "Belum ada player lain", width / 2, 40, 0xFFAAAAAA);
        }
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
