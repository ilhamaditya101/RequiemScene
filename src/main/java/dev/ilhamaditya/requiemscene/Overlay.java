package dev.ilhamaditya.requiemscene;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-viewer cinematic overlay made from private TextDisplay panels.
 * No resource pack is required. Panels follow the camera and are only
 * visible to players who are participating in the cinematic.
 */
final class Overlay {
    private static final float DISTANCE = 0.3f;
    private static final float WIDTH = 4f;
    private static final float HEIGHT = 4f;
    private static final int[] FEATHER_ALPHA = {204, 153, 102, 51};

    private final RequiemScene plugin;
    private final float half;
    private final float edge;
    private final List<TextDisplay> all = new ArrayList<>();
    private final TextDisplay top;
    private final TextDisplay bottom;
    private final TextDisplay fader;
    private final TextDisplay[] topFeather = new TextDisplay[FEATHER_ALPHA.length];
    private final TextDisplay[] bottomFeather = new TextDisplay[FEATHER_ALPHA.length];
    private double closure = -1;
    private double fade = -1;

    Overlay(RequiemScene plugin, Location at, double fov, double barSize) {
        this.plugin = plugin;
        half = (float) (DISTANCE * Math.tan(Math.toRadians(Math.max(30, Math.min(110, fov)) / 2)));
        edge = half * (1 - 2 * (float) Math.max(0, Math.min(.4, barSize)));
        top = panel(at);
        bottom = panel(at);
        for (int i = 0; i < FEATHER_ALPHA.length; i++) {
            topFeather[i] = panel(at);
            bottomFeather[i] = panel(at);
        }
        fader = panel(at);
    }

    private TextDisplay panel(Location at) {
        TextDisplay display = at.getWorld().spawn(at, TextDisplay.class, entity -> {
            entity.text(Component.text(" "));
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setDefaultBackground(false);
            entity.setBackgroundColor(Color.fromARGB(255, 0, 0, 0));
            entity.setSeeThrough(false);
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.setPersistent(false);
            entity.setVisibleByDefault(false);
        });
        all.add(display);
        return display;
    }

    void show(Player player) {
        all.forEach(display -> player.showEntity(plugin, display));
    }

    void hide(Player player) {
        all.forEach(display -> player.hideEntity(plugin, display));
    }

    void remove() {
        all.forEach(TextDisplay::remove);
        all.clear();
    }

    void update(Location camera, double newClosure, double newFade, int teleportDuration) {
        for (TextDisplay display : all) {
            display.setTeleportDuration(teleportDuration);
            display.teleport(camera);
        }

        if (newClosure != closure) {
            closure = newClosure;
            float inner = (float) (edge * (1 - closure) - half * .03 * closure);
            float strip = half * .025f;
            int strength = (int) Math.round(Math.min(1, closure * 4) * 100);

            place(top, inner, HEIGHT, DISTANCE);
            place(bottom, -inner - HEIGHT, HEIGHT, DISTANCE);

            for (int i = 0; i < FEATHER_ALPHA.length; i++) {
                int alpha = FEATHER_ALPHA[i] * strength / 100;
                float size = alpha > 0 ? strip : 0;
                place(topFeather[i], inner - strip * (i + 1), size, DISTANCE + .001f);
                place(bottomFeather[i], -inner + strip * i, size, DISTANCE + .001f);
                color(topFeather[i], alpha);
                color(bottomFeather[i], alpha);
            }
        }

        if (newFade != fade) {
            fade = newFade;
            int alpha = (int) Math.round(Math.max(0, Math.min(1, fade)) * 255);
            place(fader, -HEIGHT / 2, alpha > 0 ? HEIGHT : 0, DISTANCE + .01f);
            color(fader, alpha);
        }
    }

    private void color(TextDisplay display, int alpha) {
        display.setBackgroundColor(Color.fromARGB(alpha, 0, 0, 0));
    }

    private void place(TextDisplay display, float bottomY, float height, float depth) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(display == fader ? 0 : 1);
        display.setTransformation(new Transformation(
                new Vector3f(height > 0 ? 0.1f * WIDTH : 0, bottomY, depth),
                new Quaternionf().rotationY((float) Math.PI),
                new Vector3f(height > 0 ? WIDTH / 0.125f : 0, height / 0.25f, 1f),
                new Quaternionf()));
    }
}
