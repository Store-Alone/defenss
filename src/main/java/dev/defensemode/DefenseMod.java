package dev.defensemode;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public class DefenseMod implements ClientModInitializer {
    public static boolean lockPlayer, lockMob, autoKill, showPlayerHp, showMobHp;
    public static UUID targetPlayer;
    public static final Set<EntityType<?>> selectedMobs = new HashSet<>();

    private static LivingEntity target;
    private static volatile List<String> hudLines = List.of();
    private static int ticks;

    /** Hanya aktif kalau komputer ini yang menjalankan dunianya. */
    public static boolean allowed(MinecraftClient mc) {
        return mc.getServer() != null && mc.player != null && mc.world != null;
    }

    @Override
    public void onInitializeClient() {
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Menu Defense Mode", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyBinding.Category.create(Identifier.of("defensemode", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.wasPressed()) {
                if (allowed(mc)) mc.setScreen(new MenuScreen());
                else if (mc.player != null) mc.player.sendMessage(
                        Text.literal("Defense Mode hanya untuk dunia yang kamu host sendiri"), true);
            }
            tick(mc);
        });

        HudElementRegistry.addLast(Identifier.of("defensemode", "hud"), (ctx, counter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (!allowed(mc)) return;
            aim(mc, counter.getTickProgress(true));
            drawHud(mc, ctx);
        });
    }

    private static void tick(MinecraftClient mc) {
        if (!allowed(mc)) {
            target = null;
            targetPlayer = null;
            hudLines = List.of();
            return;
        }
        target = findTarget(mc);

        if (autoKill && mc.currentScreen == null && !mc.player.isSpectator()) {
            LivingEntity victim = nearestMob(mc, true);
            if (victim != null && mc.player.getAttackCooldownProgress(0.5f) >= 1.0f) {
                lookAt(mc, victim.getBoundingBox().getCenter(), 1.0f, 1.0f);
                mc.interactionManager.attackEntity(mc.player, victim);
                mc.player.swingHand(Hand.MAIN_HAND);
            }
        }

        if (++ticks % 5 == 0) updateHud(mc);
    }

    private static LivingEntity findTarget(MinecraftClient mc) {
        if (lockPlayer && targetPlayer != null) {
            PlayerEntity p = mc.world.getPlayerByUuid(targetPlayer);
            return p != null && p.isAlive() && !p.isSpectator() && mc.player.canSee(p) ? p : null;
        }
        return lockMob ? nearestMob(mc, false) : null;
    }

    /** Mob terdekat yang terlihat. Auto kill tanpa centangan menyasar monster saja. */
    private static LivingEntity nearestMob(MinecraftClient mc, boolean forAttack) {
        LivingEntity best = null;
        double reach = mc.player.getEntityInteractionRange();
        double bestDist = Double.MAX_VALUE;
        for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof LivingEntity living) || e instanceof PlayerEntity || !living.isAlive()) continue;
            boolean wanted = selectedMobs.contains(e.getType())
                    || (forAttack && selectedMobs.isEmpty() && e instanceof Monster);
            if (!wanted || !mc.player.canSee(e)) continue;
            double d = mc.player.getEyePos().squaredDistanceTo(e.getBoundingBox().getCenter());
            if (forAttack && d > reach * reach) continue;
            if (d < bestDist) {
                bestDist = d;
                best = living;
            }
        }
        return best;
    }

    private static void aim(MinecraftClient mc, float tickDelta) {
        if (target == null || !target.isAlive() || mc.currentScreen != null) return;
        Vec3d point = target.getLerpedPos(tickDelta).add(0, target.getHeight() * 0.6, 0);
        float speed = Math.min(1.0f, mc.getRenderTickCounter().getDynamicDeltaTicks() * 0.8f);
        lookAt(mc, point, tickDelta, speed);
    }

    private static void lookAt(MinecraftClient mc, Vec3d point, float tickDelta, float speed) {
        Vec3d d = point.subtract(mc.player.getCameraPosVec(tickDelta));
        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        mc.player.setYaw(mc.player.getYaw() + MathHelper.wrapDegrees(yaw - mc.player.getYaw()) * speed);
        mc.player.setPitch(MathHelper.clamp(
                mc.player.getPitch() + (pitch - mc.player.getPitch()) * speed, -90.0f, 90.0f));
    }

    /** Data dibaca dari server milik sendiri, jadi tetap muncul walau jauh. */
    private static void updateHud(MinecraftClient mc) {
        if (!showPlayerHp && !showMobHp) {
            hudLines = List.of();
            return;
        }
        MinecraftServer server = mc.getServer();
        UUID self = mc.player.getUuid();
        UUID chosen = targetPlayer;
        var worldKey = mc.world.getRegistryKey();
        Set<EntityType<?>> types = new HashSet<>(selectedMobs);
        boolean players = showPlayerHp, mobs = showMobHp;

        server.execute(() -> {
            var me = server.getPlayerManager().getPlayer(self);
            ServerWorld world = server.getWorld(worldKey);
            if (me == null || world == null) return;
            List<String> lines = new ArrayList<>();
            if (players) {
                lines.add("== Player ==");
                for (var p : server.getPlayerManager().getPlayerList()) {
                    if (p == me || (chosen != null && !p.getUuid().equals(chosen))) continue;
                    String where = p.getEntityWorld() == world
                            ? (int) me.distanceTo(p) + "m" : "dimensi lain";
                    lines.add(line(p.getName().getString(), p, where));
                    if (lines.size() > 8) break;
                }
            }
            if (mobs) {
                lines.add("== Mob ==");
                List<LivingEntity> found = new ArrayList<>();
                for (Entity e : world.iterateEntities()) {
                    if (!(e instanceof LivingEntity l) || e instanceof PlayerEntity || !l.isAlive()) continue;
                    if (types.isEmpty() ? e instanceof Monster : types.contains(e.getType())) found.add(l);
                }
                found.sort(Comparator.comparingDouble(me::squaredDistanceTo));
                for (LivingEntity l : found.subList(0, Math.min(6, found.size()))) {
                    lines.add(line(l.getType().getName().getString(), l, (int) me.distanceTo(l) + "m"));
                }
            }
            hudLines = List.copyOf(lines);
        });
    }

    private static String line(String name, LivingEntity e, String where) {
        return String.format("%s  %.1f/%.0f HP  %s", name, e.getHealth(), e.getMaxHealth(), where);
    }

    private static void drawHud(MinecraftClient mc, DrawContext ctx) {
        if (!showPlayerHp && !showMobHp) return;
        int y = 6;
        for (String s : hudLines) {
            int x = ctx.getScaledWindowWidth() - mc.textRenderer.getWidth(s) - 6;
            ctx.fill(x - 3, y - 2, ctx.getScaledWindowWidth() - 3, y + 9, 0x90000000);
            ctx.drawTextWithShadow(mc.textRenderer, s, x, y, s.startsWith("==") ? 0xFFFFD35C : 0xFFFFFFFF);
            y += 11;
        }
    }
}
