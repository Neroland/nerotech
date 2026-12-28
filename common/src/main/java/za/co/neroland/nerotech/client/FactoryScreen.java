package za.co.neroland.nerotech.client;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import za.co.neroland.nerolandcore.client.UpgradeSlotTooltip;

import za.co.neroland.nerotech.menu.MachineMenu;

/** What the Assembly Station's and the Control Console's screens share: the wide hull panel, its text and buttons. */
abstract class FactoryScreen<M extends MachineMenu> extends AbstractContainerScreen<M> {

    static final int WIDTH = 248;
    static final int HEIGHT = 232;

    static final int DIVIDER = 0xFF2A3542;
    static final int TROUGH = 0xFF0B1119;
    static final int TITLE = 0xFFD6ECFF;
    static final int SUBTLE = 0xFF8DA0B4;
    static final int GOOD = 0xFF3CB043;
    static final int WARN = 0xFFE0B33A;
    static final int BAD = 0xFFE0543A;
    static final int ACCENT = 0xFF24D0DE;

    private static final int PANEL = 0xFF11161D;
    private static final int PANEL_HI = 0xFF1B232E;
    private static final int EDGE = 0xFF05080D;
    private static final int WELL = 0xFF8B8B8B;
    private static final int WELL_EDGE = 0xFF373737;

    FactoryScreen(M menu, Inventory playerInventory, Component title) {
        //? if >=26.1 {
        super(menu, playerInventory, title, WIDTH, HEIGHT);
        //?} else {
        /*super(menu, playerInventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        *///?}
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 139;
    }

    /** Polls the mailbox and draws everything between the title and the player's inventory. */
    abstract void body(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY);

    // --- drawing -------------------------------------------------------------------------------------

    //? if >=26.4 {
    @Override
    public void extractContents(GuiGraphicsExtractor extractor) {
        int mouseX = extractor.mouseX();
        int mouseY = extractor.mouseY();
    //?} else if >=26.1 {
    /*@Override
    public void extractContents(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
    *///?} else {
    /*@Override
    public void render(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.render(extractor, mouseX, mouseY, partialTick);
        this.renderTooltip(extractor, mouseX, mouseY);
        slotHint(extractor, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphicsExtractor extractor, float partialTick, int mouseX, int mouseY) {
    *///?}
        int x = this.leftPos;
        int y = this.topPos;
        extractor.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, EDGE);
        extractor.fill(x, y, x + WIDTH, y + HEIGHT, PANEL);
        extractor.fill(x, y, x + WIDTH, y + 16, PANEL_HI);
        extractor.fill(x + 7, y + 16, x + WIDTH - 7, y + 17, DIVIDER);
        for (Slot slot : this.menu.slots) {
            well(extractor, x + slot.x, y + slot.y);
        }
        body(extractor, x, y, mouseX, mouseY);
        //? if >=26.4 {
        super.extractContents(extractor);
        slotHint(extractor, mouseX, mouseY);
        //?} else if >=26.1 {
        /*super.extractContents(extractor, mouseX, mouseY, partialTick);
        slotHint(extractor, mouseX, mouseY);
        *///?}
    }

    private void slotHint(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        //? if >=26.4 {
        net.minecraft.client.gui.components.inventory.SlotWidget widget = getHoveredSlot();
        Slot hovered = widget == null ? null : widget.slot();
        //?} else {
        /*Slot hovered = this.hoveredSlot;
        *///?}
        UpgradeSlotTooltip.show(extractor, this.font, hovered, mouseX, mouseY);
    }

    //? if >=26.4 {
    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor) {
    //?} else {
    /*@Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
    *///?}
        extractor.text(this.font, this.title, this.titleLabelX, this.titleLabelY, TITLE, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, SUBTLE, false);
    }

    static void well(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, WELL_EDGE);
        g.fill(x, y, x + 16, y + 16, WELL);
    }

    /** One line of text, cut to a width. */
    void line(GuiGraphicsExtractor g, Component text, int x, int y, int width, int colour) {
        String words = text.getString();
        if (this.font.width(words) > width) {
            words = this.font.plainSubstrByWidth(words, width - this.font.width("...")) + "...";
        }
        g.text(this.font, Component.literal(words), x, y, colour, false);
    }

    /** A sentence over as many lines as it takes, at most {@code most}. */
    void sentence(GuiGraphicsExtractor g, Component text, int x, int y, int width, int most, int colour) {
        List<FormattedCharSequence> rows = this.font.split(text, width);
        for (int i = 0; i < Math.min(most, rows.size()); i++) {
            g.text(this.font, rows.get(i), x, y + i * 10, colour, false);
        }
    }

    static void bar(GuiGraphicsExtractor g, int x, int y, int width, int height, float share, int colour) {
        g.fill(x, y, x + width, y + height, TROUGH);
        int filled = Math.round(Math.max(0F, Math.min(1F, share)) * width);
        if (filled > 0) {
            g.fill(x, y, x + filled, y + height, colour);
        }
    }

    // --- buttons -------------------------------------------------------------------------------------

    /** A button that presses {@code id} in the menu; {@code key} names it and {@code key}.tooltip explains it. */
    TechButton button(int x, int y, int width, String key, java.util.function.IntSupplier id) {
        TechButton button = new TechButton(this.leftPos + x, this.topPos + y, width, 14, Component.translatable(key),
                ACCENT, pressed -> press(id.getAsInt()));
        button.setTooltip(Tooltip.create(Component.translatable(key + ".tooltip")));
        addRenderableWidget(button);
        return button;
    }

    static void setVisible(TechButton button, boolean visible) {
        //? if >=26.4 {
        button.setVisible(visible);
        //?} else {
        /*button.visible = visible;
        *///?}
    }

    void press(int id) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
        }
    }

    static boolean shiftDown() {
        //? if >=1.21.9 {
        return net.minecraft.client.Minecraft.getInstance().hasShiftDown();
        //?} else {
        /*return net.minecraft.client.gui.screens.Screen.hasShiftDown();
        *///?}
    }
}
