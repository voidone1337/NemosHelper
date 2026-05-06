package com.nemo.helper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Hand;
import net.minecraft.item.Items;
import net.minecraft.item.SwordItem;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

public class NemosHelper implements ClientModInitializer {

    private static Config config = new Config();
    private static boolean macroOn = false;
    private static boolean menuOpen = false;
    private static String listening = null;
    private boolean pressed = false;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File CFG = FabricLoader.getInstance().getConfigDir().resolve("nemoshelper.json").toFile();

    @Override
    public void onInitializeClient() {
        loadCfg();
        HudRenderCallback.EVENT.register((ctx, delta) -> {
            if (menuOpen) drawMenu(ctx);
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (macroOn && !menuOpen) runMacro(mc);
            else pressed = false;
        });
    }

    // main combo logic - water bucket + cobweb/obsidian
    private void runMacro(MinecraftClient mc) {
        var player = mc.player;
        var im = mc.interactionManager;
        if (player == null || im == null) return;

        if (!mc.options.useKey.isPressed()) { pressed = false; return; }
        if (pressed) return;
        if (!(player.getMainHandStack().getItem() instanceof SwordItem)) return;
        if (!(mc.crosshairTarget instanceof BlockHitResult target)) return;

        pressed = true;

        int waterSlot = -1, blockSlot = -1;
        var blockItem = config.obsidian ? Items.OBSIDIAN : Items.COBWEB;

        for (int i = 0; i < 9; i++) {
            var stack = player.getInventory().getStack(i);
            if (waterSlot == -1 && stack.isOf(Items.WATER_BUCKET)) waterSlot = i;
            if (blockSlot == -1 && stack.isOf(blockItem)) blockSlot = i;
        }

        if (waterSlot == -1 || blockSlot == -1) return;

        int saved = player.getInventory().selectedSlot;

        if (config.bypass) {
            // packet-level bypass for stricter servers
            var net = mc.getNetworkHandler();
            if (net == null) return;
            net.sendPacket(new UpdateSelectedSlotC2SPacket(waterSlot));
            net.sendPacket(new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 0, player.getYaw(), player.getPitch()));
            net.sendPacket(new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, 0, player.getYaw(), player.getPitch()));
            net.sendPacket(new UpdateSelectedSlotC2SPacket(blockSlot));
            im.interactBlock(player, Hand.MAIN_HAND, target);
            net.sendPacket(new UpdateSelectedSlotC2SPacket(saved));
            player.getInventory().selectedSlot = saved;
        } else {
            // standard interaction path
            player.getInventory().selectedSlot = waterSlot;
            im.interactItem(player, Hand.MAIN_HAND);
            im.interactItem(player, Hand.MAIN_HAND);
            player.getInventory().selectedSlot = blockSlot;
            im.interactBlock(player, Hand.MAIN_HAND, target);
            player.getInventory().selectedSlot = saved;
        }
    }

    public static void onKey(int key) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen != null && !menuOpen) return;

        if (listening != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) { listening = null; return; }
            switch (listening) {
                case "MACRO" -> { config.macroKey = key; config.macroMouse = false; }
                case "MENU" -> { config.menuKey = key; config.menuMouse = false; }
            }
            saveCfg();
            listening = null;
            return;
        }

        if (key == GLFW.GLFW_KEY_ESCAPE && menuOpen) toggle();
        else if (key == config.menuKey && !config.menuMouse) toggle();
        else if (!config.macroMouse && key == config.macroKey && !menuOpen) flipMacro();
    }

    public static void toggle() {
        menuOpen = !menuOpen;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (menuOpen) mc.mouse.unlockCursor();
        else mc.mouse.lockCursor();
    }

    public static boolean isOpen() { return menuOpen; }

    public static boolean onMouse(int btn, int action) {
        if (listening != null && action == 1) {
            switch (listening) {
                case "MACRO" -> { config.macroKey = btn; config.macroMouse = true; }
                case "MENU" -> { config.menuKey = btn; config.menuMouse = true; }
            }
            saveCfg();
            listening = null;
            return true;
        }
        if (menuOpen) {
            if (btn == 0 && action == 1) click();
            return true;
        }
        if (config.menuMouse && btn == config.menuKey && action == 1) { toggle(); return true; }
        if (config.macroMouse && btn == config.macroKey && action == 1) { flipMacro(); return true; }
        return false;
    }

    private static void click() {
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        double mx = mc.mouse.getX() * (double) w / mc.getWindow().getWidth();
        double my = mc.mouse.getY() * (double) h / mc.getWindow().getHeight();
        int cx = w / 2, cy = h / 2;

        if (mx >= cx - 80 && mx <= cx + 80) {
            if (my >= cy - 30 && my <= cy - 15) { config.bypass = !config.bypass; saveCfg(); }
            else if (my >= cy - 10 && my <= cy + 5) { config.obsidian = !config.obsidian; saveCfg(); }
            else if (my >= cy + 10 && my <= cy + 25) listening = "MACRO";
            else if (my >= cy + 30 && my <= cy + 45) listening = "MENU";
        }
    }

    private void drawMenu(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        int cx = w / 2, cy = h / 2;

        ctx.fill(0, 0, w, h, 0x99000000);
        ctx.fill(cx - 90, cy - 60, cx + 90, cy + 80, 0xBB050505);
        ctx.drawCenteredTextWithShadow(mc.textRenderer, "§f§lNEMOS", cx, cy - 50, 0xFFFFFF);
        ctx.fill(cx - 40, cy - 40, cx + 40, cy - 39, 0x44FFFFFF);

        row(ctx, cx, cy - 30, "Bypass", config.bypass ? "§aON" : "§cOFF");
        row(ctx, cx, cy - 10, "Mode", config.obsidian ? "§dOBSIDIAN" : "§fCOBWEB");
        row(ctx, cx, cy + 10, "Macro", listening != null && listening.equals("MACRO") ? "§e???" : "§7" + keyName(config.macroKey, config.macroMouse));
        row(ctx, cx, cy + 30, "Menu", listening != null && listening.equals("MENU") ? "§e???" : "§7" + keyName(config.menuKey, config.menuMouse));

        ctx.drawCenteredTextWithShadow(mc.textRenderer, "§8Nemos Helper", cx, cy + 65, 0x666666);
    }

    private void row(DrawContext ctx, int cx, int y, String label, String val) {
        var tr = MinecraftClient.getInstance().textRenderer;
        ctx.drawTextWithShadow(tr, "§7" + label, cx - 75, y, 0xAAAAAA);
        ctx.drawTextWithShadow(tr, val, cx + 10, y, 0xFFFFFF);
        ctx.fill(cx - 75, y + 12, cx + 75, y + 13, 0x11FFFFFF);
    }

    private String keyName(int k, boolean mouse) {
        if (mouse) return "M" + (k + 1);
        if (k >= GLFW.GLFW_KEY_F1 && k <= GLFW.GLFW_KEY_F12) return "F" + (k - GLFW.GLFW_KEY_F1 + 1);
        if (k == GLFW.GLFW_KEY_UP) return "UP";
        if (k == GLFW.GLFW_KEY_DOWN) return "DOWN";
        if (k == GLFW.GLFW_KEY_LEFT) return "LEFT";
        if (k == GLFW.GLFW_KEY_RIGHT) return "RIGHT";
        if (k == GLFW.GLFW_KEY_CAPS_LOCK) return "CAPS";
        if (k == GLFW.GLFW_KEY_DELETE) return "DEL";
        if (k == GLFW.GLFW_KEY_INSERT) return "INS";
        if (k == GLFW.GLFW_KEY_HOME) return "HOME";
        if (k == GLFW.GLFW_KEY_END) return "END";
        if (k == GLFW.GLFW_KEY_PAGE_UP) return "PGUP";
        if (k == GLFW.GLFW_KEY_PAGE_DOWN) return "PGDN";
        if (k == GLFW.GLFW_KEY_LEFT_CONTROL) return "LCTRL";
        if (k == GLFW.GLFW_KEY_LEFT_SHIFT) return "LSHIFT";
        if (k == GLFW.GLFW_KEY_LEFT_ALT) return "LALT";
        if (k == GLFW.GLFW_KEY_RIGHT_CONTROL) return "RCTRL";
        if (k == GLFW.GLFW_KEY_RIGHT_SHIFT) return "RSHIFT";
        if (k == GLFW.GLFW_KEY_RIGHT_ALT) return "RALT";
        if (k == GLFW.GLFW_KEY_BACKSPACE) return "BCK";
        if (k == GLFW.GLFW_KEY_ENTER) return "ENT";
        if (k == GLFW.GLFW_KEY_TAB) return "TAB";
        if (k == GLFW.GLFW_KEY_SPACE) return "SPC";
        String n = GLFW.glfwGetKeyName(k, 0);
        return n != null ? n.toUpperCase() : "K" + k;
    }

    public static void flipMacro() {
        macroOn = !macroOn;
        if (MinecraftClient.getInstance().player != null)
            MinecraftClient.getInstance().player.sendMessage(
                net.minecraft.text.Text.of("§8[§fNemos§8] Macro: " + (macroOn ? "§aON" : "§cOFF")), true);
    }

    private static void saveCfg() {
        try (FileWriter w = new FileWriter(CFG)) { GSON.toJson(config, w); } catch (IOException ignored) {}
    }

    private static void loadCfg() {
        if (!CFG.exists()) return;
        try (FileReader r = new FileReader(CFG)) { config = GSON.fromJson(r, Config.class); } catch (IOException ignored) {}
    }

    private static class Config {
        int menuKey = GLFW.GLFW_KEY_K;
        int macroKey = GLFW.GLFW_KEY_X;
        boolean macroMouse = false;
        boolean menuMouse = false;
        boolean bypass = false;
        boolean obsidian = false;
    }
}
