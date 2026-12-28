package za.co.neroland.nerotech.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerotech.factory.Blueprint;
import za.co.neroland.nerotech.factory.BlueprintCode;
import za.co.neroland.nerotech.factory.BlueprintItem;
import za.co.neroland.nerotech.network.BlueprintEditPayload;
import za.co.neroland.nerotech.network.NeroTechNetwork;

/** The Factory Blueprint's own screen: its name, and its share code to copy or paste. The server does the changes. */
public class BlueprintScreen extends Screen {

    private static final String GUI = "gui.nerotech.blueprint.";
    private static final int WIDTH = 220;
    private static final int HEIGHT = 112;

    private final InteractionHand hand;
    private EditBox name;
    private TechButton copy;
    private Component note = Component.empty();
    private String shownCode = "";

    protected BlueprintScreen(InteractionHand hand) {
        super(Component.translatable("item.nerotech.factory_blueprint"));
        this.hand = hand;
    }

    public static void open(InteractionHand hand) {
        BlueprintScreen screen = new BlueprintScreen(hand);
        //? if >=26.2 {
        Minecraft.getInstance().gui.setScreen(screen);
        //?} else {
        /*Minecraft.getInstance().setScreen(screen);
        *///?}
    }

    private ItemStack stack() {
        Minecraft client = Minecraft.getInstance();
        return client.player == null ? ItemStack.EMPTY : client.player.getItemInHand(this.hand);
    }

    @Override
    protected void init() {
        int x = (this.width - WIDTH) / 2;
        int y = (this.height - HEIGHT) / 2;
        String typed = this.name == null ? null : this.name.getValue();
        this.name = new EditBox(this.font, x + 10, y + 40, 146, 16, Component.translatable(GUI + "name"));
        this.name.setMaxLength(Blueprint.MAX_NAME);
        this.name.setHint(Component.translatable(GUI + "name"));
        addRenderableWidget(this.name);
        button(x + 160, y + 41, 50, "rename", () -> send(false, this.name.getValue()), "renamed");
        this.copy = button(x + 10, y + 64, 97, "copy", () -> Minecraft.getInstance().keyboardHandler.setClipboard(
                BlueprintItem.code(stack())), "copied");
        button(x + 113, y + 64, 97, "paste", this::paste, null);
        this.shownCode = "";
        refresh();
        if (typed != null) {
            this.name.setValue(typed);
        }
    }

    private TechButton button(int x, int y, int width, String key, Runnable press, String done) {
        TechButton button = new TechButton(x, y, width, 14, Component.translatable(GUI + key), FactoryScreen.ACCENT,
                pressed -> {
                    press.run();
                    if (done != null) {
                        this.note = Component.translatable(GUI + done);
                    }
                });
        button.setTooltip(Tooltip.create(Component.translatable(GUI + key + ".tooltip")));
        return addRenderableWidget(button);
    }

    private void paste() {
        String code = Minecraft.getInstance().keyboardHandler.getClipboard().strip();
        // Checked here for the quick answer; the server reads the code again itself.
        boolean readable = code.length() <= BlueprintCode.LONGEST && BlueprintCode.decode(code) != null;
        if (readable) {
            send(true, code);
        }
        this.note = Component.translatable(GUI + (readable ? "pasted" : "no_code"));
    }

    private void send(boolean paste, String text) {
        NeroTechNetwork.sendToServer(new BlueprintEditPayload(this.hand == InteractionHand.OFF_HAND, paste, text));
    }

    /** Follows the item: a new drawing brings its own name. */
    private void refresh() {
        String code = BlueprintItem.code(stack());
        if (!code.equals(this.shownCode)) {
            this.shownCode = code;
            Blueprint drawn = BlueprintItem.drawing(code);
            this.name.setValue(drawn == null ? "" : drawn.name());
        }
        this.copy.active = !code.isEmpty();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(stack().getItem() instanceof BlueprintItem)) {
            onClose();
            return;
        }
        refresh();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void body(GuiGraphicsExtractor g) {
        int x = (this.width - WIDTH) / 2;
        int y = (this.height - HEIGHT) / 2;
        g.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, 0xFF05080D);
        g.fill(x, y, x + WIDTH, y + HEIGHT, 0xFF11161D);
        g.fill(x, y, x + WIDTH, y + 16, 0xFF1B232E);
        g.fill(x + 7, y + 16, x + WIDTH - 7, y + 17, FactoryScreen.DIVIDER);
        g.text(this.font, this.title, x + 8, y + 5, FactoryScreen.TITLE, false);
        Blueprint drawn = BlueprintItem.drawing(stack());
        g.text(this.font, drawn == null ? Component.translatable(GUI + "blank")
                : Component.translatable("item.nerotech.factory_blueprint.size", drawn.sizeX(), drawn.sizeY(),
                        drawn.sizeZ(), drawn.cells().size()), x + 10, y + 24, FactoryScreen.SUBTLE, false);
        g.text(this.font, this.note, x + 10, y + 90, FactoryScreen.GOOD, false);
    }

    //? if >=1.21.9 {
    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
    //?} else {
    /*@Override
    public boolean keyPressed(int key, int scan, int modifiers) {
    *///?}
        if (key == InputConstants.KEY_RETURN && this.name.isFocused()) {
            send(false, this.name.getValue());
            this.note = Component.translatable(GUI + "renamed");
            return true;
        }
        //? if >=1.21.9 {
        return super.keyPressed(event);
        //?} else {
        /*return super.keyPressed(key, scan, modifiers);
        *///?}
    }

    //? if >=26.4 {
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        body(graphics);
        super.extractRenderState(graphics);
    }
    //?} else if >=26.1 {
    /*@Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        body(graphics);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
    *///?} else if >=1.20.2 {
    /*@Override
    public void renderBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        body(graphics);
    }
    *///?} else {
    /*@Override
    public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics);
        body(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
    *///?}
}
