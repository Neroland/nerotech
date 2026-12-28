package za.co.neroland.nerotech.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerotech.factory.Blueprint;
import za.co.neroland.nerotech.factory.BlueprintItem;
import za.co.neroland.nerotech.machine.factory.AssemblyStationBlockEntity;
import za.co.neroland.nerotech.machine.factory.AssemblyStationMenu;
import za.co.neroland.nerotech.machine.factory.Halt;
import za.co.neroland.nerotech.network.AssemblyStationPayload;
import za.co.neroland.nerotech.network.ClientFactoryStats;

/** The Assembly Station's screen: what is on the blueprint, what it still takes, and where the line will stand. */
public class AssemblyStationScreen extends FactoryScreen<AssemblyStationMenu> {

    private static final String GUI = "gui.nerotech.assembly_station.";
    private static final int ROWS = 4;
    private static final int LIST_X = 180;
    private static final int LIST_Y = 48;

    private @Nullable AssemblyStationPayload latest;
    private @Nullable TechButton build;

    public AssemblyStationScreen(AssemblyStationMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected void init() {
        super.init();
        this.build = button(180, 20, 60, GUI + "build", () -> AssemblyStationMenu.BUILD);
        // Hold Shift to move eight blocks at a time.
        String[] ways = {"left", "right", "up", "down", "further", "nearer"};
        for (int i = 0; i < ways.length; i++) {
            int way = i;
            button(LIST_X + i % 2 * 31, 126 + i / 2 * 15, 29, GUI + ways[i],
                    () -> (shiftDown() ? AssemblyStationMenu.MOVE_FAR : AssemblyStationMenu.MOVE) + way);
        }
        button(LIST_X, 171, 60, GUI + "turn", () -> AssemblyStationMenu.TURN);
        button(LIST_X, 186, 60, GUI + "recentre", () -> AssemblyStationMenu.RECENTRE);
        button(LIST_X, 201, 60, GUI + "hologram", () -> AssemblyStationMenu.HOLOGRAM);
    }

    @Override
    void body(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY) {
        AssemblyStationPayload pending = ClientFactoryStats.station(this.menu.containerId);
        if (pending != null) {
            this.latest = pending;
        }
        AssemblyStationPayload data = this.latest;
        ItemStack stack = this.menu.slots.get(AssemblyStationBlockEntity.BLUEPRINT_SLOT).getItem();
        Blueprint drawn = BlueprintItem.drawing(stack);
        boolean building = data != null && data.building();
        if (this.build != null) {
            this.build.active = drawn != null || building;
            this.build.setMessage(Component.translatable(GUI + (building ? "stop" : "build")));
        }
        if (drawn == null) {
            sentence(g, Component.translatable(GUI + (stack.isEmpty() ? "empty" : "blank")), x + 30, y + 20, 146, 3,
                    SUBTLE);
        } else {
            line(g, stack.getHoverName(), x + 30, y + 20, 146, TITLE);
            line(g, Component.translatable("item.nerotech.factory_blueprint.size", drawn.sizeX(), drawn.sizeY(),
                    drawn.sizeZ(), drawn.cells().size()), x + 30, y + 30, 146, SUBTLE);
        }
        if (drawn != null && data != null && data.total() > 0) {
            progress(g, x, y, data, building);
            materials(g, x, y, data);
        }
        // Energy, under the stock.
        line(g, Component.translatable(GUI + "energy"), x + 9, y + 108, 80, SUBTLE);
        bar(g, x + 9, y + 119, 84, 5, this.menu.energyFraction(), 0xFFE8D44D);
    }

    private void progress(GuiGraphicsExtractor g, int x, int y, AssemblyStationPayload data, boolean building) {
        bar(g, x + 9, y + 43, 162, 4, data.placed() / (float) data.total(), GOOD);
        Halt halt = Halt.of(data.halt());
        BlockPos at = data.haltAt();
        Component status;
        int colour = SUBTLE;
        if (building && halt != Halt.NONE) {
            status = at == null ? Component.translatable(halt.key())
                    : Component.translatable(halt.key(), at.getX(), at.getY(), at.getZ());
            colour = WARN;
        } else if (data.placed() + data.unknown() >= data.total()) {
            status = data.unknown() > 0 ? Component.translatable(GUI + "done_without", data.unknown())
                    : Component.translatable(GUI + "done");
            colour = GOOD;
        } else if (!building && data.inTheWay() > 0) {
            status = Component.translatable(GUI + "in_the_way", data.inTheWay());
            colour = WARN;
        } else {
            status = Component.translatable(GUI + "placed", data.placed(), data.total());
        }
        sentence(g, status, x + 9, y + 49, 166, 2, colour);
    }

    private void materials(GuiGraphicsExtractor g, int x, int y, AssemblyStationPayload data) {
        if (data.rows().isEmpty()) {
            return;
        }
        g.text(this.font, Component.translatable(GUI + "needs"), x + LIST_X, y + 38, TITLE, false);
        for (int i = 0; i < Math.min(ROWS, data.rows().size()); i++) {
            AssemblyStationPayload.Row row = data.rows().get(i);
            int rowY = y + LIST_Y + i * 17;
            g.item(new ItemStack(BuiltInRegistries.ITEM.byId(row.item())), x + LIST_X, rowY);
            line(g, Component.literal(small(Math.min(row.have(), row.need())) + "/" + small(row.need())),
                    x + LIST_X + 19, rowY + 4, 44, row.enough() ? GOOD : BAD);
        }
        if (data.rows().size() > ROWS) {
            line(g, Component.translatable(GUI + "more", data.rows().size() - ROWS), x + LIST_X, y + LIST_Y + ROWS * 17,
                    62, SUBTLE);
        }
    }

    private static String small(int count) {
        return count >= 1000 ? count / 1000 + "k" : Integer.toString(count);
    }
}
