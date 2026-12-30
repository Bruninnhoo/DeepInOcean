package dev.brunodev.ships.client;

import dev.brunodev.ships.net.OpenChart;
import dev.brunodev.ships.net.SetCourse;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** The chart on the bridge: the port, the fishing grounds, the ship, and a red line to where it is bound. A click on a ground sets the course. */
public final class ChartScreen extends Screen {
    private static final int WIDTH = 330, HEIGHT = 222, FOOT = 30, INK = 0xFF3B2E20, RED = 0xFFB02A1E, NOTHING = -2, PORT = -1;
    /** Pixels per block, and where the port is on the sheet. */
    private static final double SCALE = 0.115;
    private static final int PORT_X = 46;
    private OpenChart chart;
    private int left, top;
    private double mouseX, mouseY;

    private ChartScreen(OpenChart chart) {
        super(Component.literal("Carta náutica"));
        this.chart = chart;
    }

    static void show(OpenChart chart) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof ChartScreen open) open.chart = chart;
        else mc.gui.setScreen(new ChartScreen(chart));
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
    }

    private double x(double x) {
        return left + PORT_X + x * SCALE;
    }

    private double y(double z) {
        return top + (HEIGHT - FOOT) / 2.0 + 4 + z * SCALE;
    }

    /** Top of its name: below it, or above when that is off the sheet. */
    private int label(OpenChart.Ground g) {
        double r = g.r() * SCALE, low = y(g.z()) + r + 2;
        return (int) (low + 10 > top + HEIGHT - FOOT ? y(g.z()) - r - 10 : low);
    }

    /** What is there on the sheet: a ground, the port or nothing. */
    private int at(double px, double py) {
        List<OpenChart.Ground> grounds = chart.grounds();
        for (int i = 0; i < grounds.size(); i++) {
            OpenChart.Ground g = grounds.get(i);
            // Its name counts, too
            double dx = px - x(g.x()), dy = py - y(g.z()), below = py - label(g);
            if (Math.hypot(dx, dy) < g.r() * SCALE + 2 || Math.abs(dx) < font.width(g.name()) / 2.0 + 2 && below >= 0 && below < 10) return i;
        }
        return Math.hypot(px - x(-20), py - y(0)) < 15 ? PORT : NOTHING;
    }

    @Override
    public void mouseMoved(double x, double y) {
        mouseX = x;
        mouseY = y;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        int hit = event.isLeftMouse() ? at(event.x(), event.y()) : NOTHING;
        if (hit == NOTHING) return super.mouseClicked(event, twice);
        ClientPacketDistributor.sendToServer(new SetCourse(chart.ship(), hit));
        if (minecraft.player != null) minecraft.player.playSound(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.6f, 1.2f);
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        int right = left + WIDTH, foot = top + HEIGHT - FOOT;
        g.fill(left - 4, top - 4, right + 4, top + HEIGHT + 4, 0xFF2A1D12);
        g.fill(left, top, right, top + HEIGHT, 0xFFD9C89E);
        // Stains and folds
        for (int i = 0; i < 26; i++) {
            int sx = left + 4 + i * 137 % (WIDTH - 40), sy = top + 4 + i * 71 % (HEIGHT - 24), w = 8 + i * 13 % 26;
            g.fill(sx, sy, sx + w, sy + w / 2, 0x10704A20);
        }
        for (int i = 1; i < 3; i++) g.fill(left + i * WIDTH / 3, top, left + i * WIDTH / 3 + 1, top + HEIGHT, 0x18402810);
        for (int x = left + PORT_X % 29; x < right; x += 29) g.fill(x, top + 5, x + 1, foot, 0x18304860);
        for (int y = top + 13; y < foot; y += 29) g.fill(left + 5, y, right - 5, y + 1, 0x18304860);
        for (int[] e : new int[][] {{left + 4, top + 4, right - 4, top + 5}, {left + 4, foot, right - 4, foot + 1}, {left + 4, top + 4, left + 5, foot}, {right - 5, top + 4, right - 4, foot}}) g.fill(e[0], e[1], e[2], e[3], INK);

        // The island, with the quay on its east side
        for (int dy = -7; dy <= 7; dy++) {
            int w = (int) Math.round(7 * Math.sqrt(1 - dy * dy / 56.0) + (dy * 5 & 3) * 0.4), cx = (int) x(-74), cy = (int) y(0);
            g.fill(cx - w, cy + dy, cx + w, cy + dy + 1, 0xFF9A8455);
        }
        dot(g, x(0), y(0), 4, chart.course() == PORT ? RED : INK);
        g.text(font, "Porto", (int) x(-60) - font.width("Porto") / 2, (int) y(0) + 10, INK, false);

        int over = at(mouseX, mouseY);
        List<OpenChart.Ground> grounds = chart.grounds();
        for (int i = 0; i < grounds.size(); i++) {
            OpenChart.Ground it = grounds.get(i);
            boolean bound = i == chart.course();
            double cx = x(it.x()), cy = y(it.z()), r = it.r() * SCALE;
            int color = bound ? RED : INK, steps = (int) (r * 6);
            for (int k = 0; k < steps; k++) {
                if (!bound && k % 5 > 2) continue;   // a broken line around those nobody chose
                double a = k * 2 * Math.PI / steps;
                dot(g, cx + Math.cos(a) * r, cy + Math.sin(a) * r, bound || i == over ? 2 : 1, color);
            }
            fish(g, (int) cx, (int) cy, color);
            g.text(font, it.name(), (int) cx - font.width(it.name()) / 2, label(it), color, false);
        }
        // The course, in red pencil, from the ship
        double sx = Math.clamp(x(chart.x()), left + 8, right - 8), sy = Math.clamp(y(chart.z()), top + 8, foot - 6);
        double tx = chart.course() < 0 ? x(0) : x(grounds.get(chart.course()).x()), ty = chart.course() < 0 ? y(0) : y(grounds.get(chart.course()).z()), far = Math.hypot(tx - sx, ty - sy);
        for (int i = 0; i < far; i++) if (i % 6 < 4) dot(g, sx + (tx - sx) * i / far, sy + (ty - sy) * i / far, 1, RED);
        dot(g, sx, sy, 5, 0xFF1D3A5C);
        dot(g, sx, sy, 3, 0xFFF4F0E4);

        int shown = over == NOTHING ? chart.course() : over;
        String name = "Porto velho", note = "Casa.";
        double x = 0, z = 0;
        if (shown >= 0) {
            OpenChart.Ground it = grounds.get(shown);
            name = it.name();
            note = it.note();
            x = it.x();
            z = it.z();
        }
        g.text(font, (shown == chart.course() ? "Rumo: " : "") + name, left + 9, foot + 5, shown == chart.course() ? RED : INK, false);
        String miles = Math.round(Math.hypot(x - chart.x(), z - chart.z()) / 10) * 10 + " m";
        g.text(font, miles, right - 9 - font.width(miles), foot + 5, INK, false);
        g.text(font, "\"" + note + "\"", left + 9, foot + 17, 0xFF6A573A, false);
    }

    private static void fish(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x - 3, y - 1, x + 3, y + 1, color);
        g.fill(x - 2, y - 2, x + 2, y + 2, color);
        g.fill(x + 3, y - 2, x + 5, y - 1, color);
        g.fill(x + 3, y + 1, x + 5, y + 2, color);
    }

    private static void dot(GuiGraphicsExtractor g, double x, double y, int size, int color) {
        int x0 = (int) Math.round(x - size / 2.0), y0 = (int) Math.round(y - size / 2.0);
        g.fill(x0, y0, x0 + size, y0 + size, color);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
