package za.co.neroland.nerotech.machine.factory;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;

import za.co.neroland.nerotech.machine.NeroTechMachineBlockEntity;
import za.co.neroland.nerotech.menu.MachineMenu;
import za.co.neroland.nerotech.menu.UpgradeSlotHints;
import za.co.neroland.nerotech.network.AssemblyStationPayload;

/** The Assembly Station's menu: the blueprint, eighteen stock slots, and the buttons that move and build the line. */
public class AssemblyStationMenu extends MachineMenu {

    public static final int BUILD = 0;
    public static final int TURN = 1;
    /** Six buttons: left, right, up, down, further, nearer; {@link #MOVE_FAR} moves eight blocks. */
    public static final int MOVE = 2;
    public static final int HOLOGRAM = 8;
    public static final int RECENTRE = 9;
    public static final int MOVE_FAR = 12;

    private static final int[][] WAYS = {{-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    public AssemblyStationMenu(int id, Inventory playerInventory) {
        this(id, playerInventory,
                new SimpleContainer(AssemblyStationBlockEntity.SLOTS + NeroTechMachineBlockEntity.UPGRADE_SLOTS),
                new SimpleContainerData(7));
    }

    public AssemblyStationMenu(int id, Inventory playerInventory, Container container, ContainerData data) {
        super(FactoryContent.ASSEMBLY_STATION_MENU.get(), id, container, data, AssemblyStationBlockEntity.SLOTS);
        addSlot(new PredicateSlot(container, AssemblyStationBlockEntity.BLUEPRINT_SLOT, 9, 21));
        for (int i = 0; i < 18; i++) {
            addSlot(new PredicateSlot(container, AssemblyStationBlockEntity.FIRST_STOCK + i, 9 + i % 9 * 18,
                    66 + i / 9 * 18));
        }
        addUpgradeAndPlayerSlots(playerInventory, 99, 126, 4, 150);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(serverMachine() instanceof AssemblyStationBlockEntity station) || !(player instanceof ServerPlayer server)
                || player.isSpectator()) {
            return false;
        }
        if (id == BUILD && station.getLevel() instanceof ServerLevel level) {
            station.press(server, level);
        } else if (id == TURN) {
            station.turn();
        } else if (id == HOLOGRAM) {
            station.toggleHologram();
        } else if (id == RECENTRE) {
            station.recentre();
        } else if (id >= MOVE && id < MOVE + 6 || id >= MOVE_FAR && id < MOVE_FAR + 6) {
            int step = id >= MOVE_FAR ? 8 : 1;
            int[] way = WAYS[id - (id >= MOVE_FAR ? MOVE_FAR : MOVE)];
            station.move(way[0] * step, way[1] * step, way[2] * step);
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected CustomPacketPayload analyticsPayload(NeroTechMachineBlockEntity machine) {
        return AssemblyStationPayload.of(this.containerId, (AssemblyStationBlockEntity) machine);
    }

    @Override
    protected List<Component> upgradeSlotHint() {
        return UpgradeSlotHints.cleanWorker();
    }
}
