package dev.brunodev.ships.client;

import dev.brunodev.ships.Contract;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.net.OpenShop;
import dev.brunodev.ships.net.ShopBuy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** The shop: a stained price list on an old board. */
public final class ShopScreen extends Screen {
    private static final int WIDTH = 250, HEIGHT = 172, ROW = 30, LIST = 58;
    private static final String[] NAMES = {"Óleo de motor", "Filtro de água", "Chapa de aço"}, USES = {"Deixa o motor como novo", "Troca o filtro entupido", "Tampa cano estourado"};
    private final ItemStack[] icons = {new ItemStack(ShipsMod.OIL_CAN.get()), new ItemStack(ShipsMod.WATER_FILTER.get()), new ItemStack(Items.IRON_TRAPDOOR)};
    private OpenShop shop;
    private int left, top;

    private ShopScreen(OpenShop shop) {
        super(Component.literal("Loja do Seu Anchova"));
        this.shop = shop;
    }

    static void show(OpenShop shop) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof ShopScreen open) {
            open.shop = shop;
            open.rebuildWidgets();
        } else mc.gui.setScreen(new ShopScreen(shop));
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        for (int kind = 0; kind < NAMES.length; kind++) {
            int k = kind;
            Button buy = Button.builder(Component.literal("$" + Contract.PRICES[kind]), b -> ClientPacketDistributor.sendToServer(new ShopBuy(shop.keeper(), k)))
                .bounds(left + WIDTH - 62, top + LIST + kind * ROW + 4, 50, 20).build();
            buy.active = shop.docked() && shop.money() >= Contract.PRICES[kind] && shop.stock(kind) < Contract.SHELF;
            addRenderableWidget(buy);
        }
        addRenderableWidget(Button.builder(Component.literal("Sair"), b -> onClose()).bounds(left + WIDTH - 62, top + HEIGHT - 24, 50, 18).build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        // Boards, nailed together
        g.fill(left - 3, top - 3, left + WIDTH + 3, top + HEIGHT + 3, 0xFF1D1712);
        for (int y = 0; y < HEIGHT; y += 24) {
            g.fill(left, top + y, left + WIDTH, top + Math.min(HEIGHT, y + 23), y / 24 % 2 == 0 ? 0xFF5B4B3A : 0xFF524333);
            for (int x : new int[] {4, WIDTH - 6}) g.fill(left + x, top + y + 10, left + x + 2, top + y + 12, 0xFF2A2019);
        }
        g.fill(left + 10, top + LIST - 2, left + WIDTH - 8, top + LIST + NAMES.length * ROW, 0xFFD8CBA6);
        g.text(font, title, left + 12, top + 9, 0xFFF0D9A0);
        String money = "$" + shop.money();
        g.text(font, money, left + WIDTH - 12 - font.width(money), top + 9, 0xFFA6E07A);
        int at = top + 25;
        for (var row : font.split(Component.literal("\"" + shop.line() + "\""), WIDTH - 24)) {
            g.text(font, row, left + 12, at, shop.docked() ? 0xFFE8E0D0 : 0xFFFFA080);
            at += 11;
        }
        for (int kind = 0; kind < NAMES.length; kind++) {
            int y = top + LIST + kind * ROW;
            if (kind > 0) g.fill(left + 14, y - 1, left + WIDTH - 12, y, 0xFFB5A67E);
            g.item(icons[kind], left + 15, y + 6);
            g.text(font, NAMES[kind], left + 38, y + 5, 0xFF33281C, false);
            int n = shop.stock(kind);
            g.text(font, USES[kind], left + 38, y + 16, 0xFF7A6A4E, false);
            String aboard = n >= Contract.SHELF ? "cheio" : "x" + n;
            g.text(font, aboard, left + WIDTH - 68 - font.width(aboard), y + 5, n == 0 ? 0xFFB03020 : 0xFF33281C, false);
        }
        g.text(font, "x: quantos há a bordo", left + 12, top + HEIGHT - 18, 0xFFB8A98C);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
