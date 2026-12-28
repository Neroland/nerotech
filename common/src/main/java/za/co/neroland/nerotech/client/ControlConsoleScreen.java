package za.co.neroland.nerotech.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerotech.factory.BlueprintBlocks;
import za.co.neroland.nerotech.factory.LineAnalysis;
import za.co.neroland.nerotech.factory.TargetRule;
import za.co.neroland.nerotech.machine.factory.ControlConsoleBlockEntity;
import za.co.neroland.nerotech.machine.factory.ControlConsoleMenu;
import za.co.neroland.nerotech.network.ClientFactoryStats;
import za.co.neroland.nerotech.network.ControlConsolePayload;

/** The Control Console's screen: the lines on the left, the chosen line's verdict, steps and program on the right. */
public class ControlConsoleScreen extends FactoryScreen<ControlConsoleMenu> {

    private static final String GUI = "gui.nerotech.control_console.";
    private static final int RIGHT = 100;
    private static final int RIGHT_WIDTH = 140;
    private static final int BAR = 56;
    /** Colours of {@link LineAnalysis.Doing}, in its order; the legend is the tooltip of a bar. */
    private static final int[] DOING = {GOOD, 0xFF59647A, WARN, 0xFFE0873A, BAD, 0xFFE8D44D, 0xFF3A6EA5};

    private @Nullable ControlConsolePayload latest;
    private final List<TechButton> list = new ArrayList<>();
    /** Everything that works on the chosen line. */
    private final List<TechButton> tools = new ArrayList<>();
    private final TechButton[] programs = new TechButton[3];

    public ControlConsoleScreen(ControlConsoleMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        this.list.clear();
        this.tools.clear();
        for (int i = 0; i < ControlConsoleBlockEntity.MOST_LINES; i++) {
            int index = i;
            TechButton row = new TechButton(this.leftPos + 8, this.topPos + 20 + i * 15, 86, 14, Component.empty(),
                    ACCENT, pressed -> press(ControlConsoleMenu.SELECT + index));
            setVisible(row, false);
            this.list.add(addRenderableWidget(row));
        }
        this.programs[0] = tool(RIGHT, 106, 45, "run", ControlConsoleMenu.RUN);
        this.programs[1] = tool(RIGHT + 47, 106, 45, "stop", ControlConsoleMenu.STOP);
        this.programs[2] = tool(RIGHT + 94, 106, 46, "target", ControlConsoleMenu.TARGET);
        // Shift changes the count by sixteen, Ctrl by sixty-four.
        this.tools.add(button(RIGHT + 21, 122, 14, GUI + "less", () -> ControlConsoleMenu.COUNT + 3 + step()));
        this.tools.add(button(RIGHT + 37, 122, 14, GUI + "more", () -> ControlConsoleMenu.COUNT + step()));
        tool(180, 150, 60, "show", ControlConsoleMenu.SHOW);
        tool(180, 166, 60, "remove", ControlConsoleMenu.REMOVE);
        TechButton item = new TechButton(this.leftPos + RIGHT, this.topPos + 121, 18, 18, Component.empty(), ACCENT,
                pressed -> press(ControlConsoleMenu.SET_ITEM));
        item.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(GUI + "item.tooltip")));
        this.tools.add(addRenderableWidget(item));
        this.tools.forEach(button -> setVisible(button, false));
    }

    private TechButton tool(int x, int y, int width, String key, int id) {
        TechButton button = button(x, y, width, GUI + key, () -> id);
        this.tools.add(button);
        return button;
    }

    private static int step() {
        return shiftDown() ? 1 : controlDown() ? 2 : 0;
    }

    private static boolean controlDown() {
        //? if >=1.21.9 {
        return net.minecraft.client.Minecraft.getInstance().hasControlDown();
        //?} else {
        /*return net.minecraft.client.gui.screens.Screen.hasControlDown();
        *///?}
    }

    @Override
    void body(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
        ControlConsolePayload pending = ClientFactoryStats.console(this.menu.containerId);
        if (pending != null) {
            this.latest = pending;
        }
        ControlConsolePayload data = this.latest;
        ControlConsolePayload.Detail detail = data == null ? null : data.detail();
        this.tools.forEach(button -> setVisible(button, detail != null));
        for (int i = 0; i < this.list.size(); i++) {
            TechButton row = this.list.get(i);
            boolean known = data != null && i < data.lines().size();
            setVisible(row, known);
            if (known) {
                row.setMessage(name(data.lines().get(i), i));
                row.setSelected(i == data.selected());
            }
        }
        if (detail == null) {
            sentence(g, Component.translatable(GUI + (data == null ? "waiting" : "empty")), x + 9, y + 22, 228, 8,
                    SUBTLE);
            return;
        }
        ControlConsolePayload.Row chosen = data.lines().get(data.selected());
        for (int i = 0; i < this.programs.length; i++) {
            this.programs[i].setSelected(i == chosen.mode());
        }
        verdict(g, x + RIGHT, y + 20, chosen, detail);
        for (int i = 0; i < detail.steps().size(); i++) {
            step(g, x + RIGHT, y + 43 + i * 10, detail.steps().get(i), i == detail.step(), mouseX, mouseY);
        }
        if (detail.item() >= 0) {
            line(g, Component.translatable(GUI + "stored", detail.stored(), detail.count()), x + RIGHT + 54, y + 125,
                    RIGHT_WIDTH - 54, detail.stored() >= detail.count() ? GOOD : SUBTLE);
        } else {
            line(g, Component.translatable(GUI + "no_item"), x + RIGHT + 54, y + 125, RIGHT_WIDTH - 54, SUBTLE);
        }
    }

    /** The item is drawn over its button, so after the widgets. */
    //? if >=26.4 {
    @Override
    public void extractContents(GuiGraphicsExtractor extractor) {
        super.extractContents(extractor);
        targetItem(extractor);
    }
    //?} else if >=26.1 {
    /*@Override
    public void extractContents(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.extractContents(extractor, mouseX, mouseY, partialTick);
        targetItem(extractor);
    }
    *///?} else {
    /*@Override
    public void render(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        super.render(extractor, mouseX, mouseY, partialTick);
        targetItem(extractor);
    }
    *///?}

    private void targetItem(GuiGraphicsExtractor g) {
        if (this.latest != null && this.latest.detail() != null && this.latest.detail().item() >= 0) {
            g.item(new ItemStack(BuiltInRegistries.ITEM.byId(this.latest.detail().item())), this.leftPos + RIGHT + 1,
                    this.topPos + 122);
        }
    }

    private static Component name(ControlConsolePayload.Row row, int index) {
        return row.name().isEmpty() ? Component.translatable(GUI + "line", index + 1) : Component.literal(row.name());
    }

    private void verdict(GuiGraphicsExtractor g, int x, int y, ControlConsolePayload.Row chosen,
            ControlConsolePayload.Detail detail) {
        LineAnalysis.Verdict verdict = LineAnalysis.Verdict.values()[Math.floorMod(chosen.verdict(),
                LineAnalysis.Verdict.values().length)];
        Component kind = detail.step() < 0 ? Component.empty() : block(detail.steps().get(detail.step()).kind());
        String key = GUI + "verdict." + verdict.name().toLowerCase(Locale.ROOT);
        if (verdict == LineAnalysis.Verdict.HELD && chosen.mode() == TargetRule.Mode.TARGET.ordinal()) {
            key = GUI + "verdict.target_reached";
        }
        int colour = switch (verdict) {
            case HEALTHY -> GOOD;
            case EMPTY, HELD, NOT_RUNNING -> SUBTLE;
            case NO_POWER, OVERHEATING -> BAD;
            default -> WARN;
        };
        sentence(g, Component.translatable(key, kind), x, y, RIGHT_WIDTH, 2, colour);
    }

    private void step(GuiGraphicsExtractor g, int x, int y, ControlConsolePayload.Step step, boolean about, int mouseX,
            int mouseY) {
        Component name = block(step.kind());
        line(g, step.machines() > 1 ? Component.literal(step.machines() + "x ").append(name) : name, x, y,
                RIGHT_WIDTH - BAR - 4, about ? TITLE : SUBTLE);
        int left = x + RIGHT_WIDTH - BAR;
        g.fill(left, y + 1, left + BAR, y + 7, TROUGH);
        int drawn = 0;
        int sum = 0;
        for (int i = 0; i < step.permille().length; i++) {
            sum += step.permille()[i];
            int to = Math.min(BAR, Math.round(sum * BAR / 1000F));
            if (to > drawn) {
                g.fill(left + drawn, y + 1, left + to, y + 7, DOING[i]);
                drawn = to;
            }
        }
        if (mouseX >= left && mouseX < left + BAR && mouseY >= y && mouseY < y + 9) {
            List<Component> lines = new ArrayList<>();
            lines.add(name);
            for (LineAnalysis.Doing doing : LineAnalysis.Doing.values()) {
                int share = step.permille()[doing.ordinal()];
                if (share >= 5) {
                    lines.add(Component.translatable(GUI + "doing." + doing.name().toLowerCase(Locale.ROOT),
                            (share + 5) / 10).withStyle(style -> style.withColor(DOING[doing.ordinal()] & 0xFFFFFF)));
                }
            }
            //? if >=1.21.6 {
            g.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
            //?} else {
            /*g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
            *///?}
        }
    }

    private static Component block(String id) {
        Item item = BlueprintBlocks.item(id);
        return item == null ? Component.literal(id) : new ItemStack(item).getHoverName();
    }
}
