package za.co.neroland.nerotech.machine.factory;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerotech.factory.TargetRule;
import za.co.neroland.nerotech.machine.NeroTechMachineBlockEntity;
import za.co.neroland.nerotech.menu.MachineMenu;
import za.co.neroland.nerotech.network.ControlConsolePayload;

/** The Control Console's menu: which line is looked at, its program and its target. It has no slots of its own. */
public class ControlConsoleMenu extends MachineMenu {

    /** Six buttons, one for each line. */
    public static final int SELECT = 0;
    public static final int RUN = 10;
    public static final int STOP = 11;
    public static final int TARGET = 12;
    public static final int SET_ITEM = 13;
    /** Six buttons: one, sixteen or sixty-four more, then fewer. */
    public static final int COUNT = 20;
    public static final int REMOVE = 30;
    public static final int SHOW = 31;

    private static final int[] STEPS = {1, 16, 64, -1, -16, -64};

    /** The line this player looks at. */
    private int selected;

    public ControlConsoleMenu(int id, Inventory playerInventory) {
        this(id, playerInventory, new SimpleContainer(NeroTechMachineBlockEntity.UPGRADE_SLOTS),
                new SimpleContainerData(7));
    }

    public ControlConsoleMenu(int id, Inventory playerInventory, Container container, ContainerData data) {
        super(FactoryContent.CONTROL_CONSOLE_MENU.get(), id, container, data, 0);
        captureStatsTarget(playerInventory);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                //? if >=26.4 {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 150 + row * 18,
                        Slot.Section.INVENTORY));
                //?} else {
                /*addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 150 + row * 18));
                *///?}
            }
        }
        for (int col = 0; col < 9; col++) {
            //? if >=26.4 {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 208, Slot.Section.HOTBAR));
            //?} else {
            /*addSlot(new Slot(playerInventory, col, 8 + col * 18, 208));
            *///?}
        }
    }

    /** There is nowhere to move a stack to. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(serverMachine() instanceof ControlConsoleBlockEntity console) || player.isSpectator()) {
            return false;
        }
        if (id >= SELECT && id < SELECT + ControlConsoleBlockEntity.MOST_LINES) {
            selected = id - SELECT;
        } else if (id >= COUNT && id < COUNT + STEPS.length) {
            console.changeCount(selected, STEPS[id - COUNT]);
        } else {
            switch (id) {
                case RUN -> console.program(selected, TargetRule.Mode.RUN);
                case STOP -> console.program(selected, TargetRule.Mode.STOP);
                case TARGET -> console.program(selected, TargetRule.Mode.TARGET);
                case SET_ITEM -> console.target(selected, getCarried());
                case REMOVE -> {
                    console.remove(selected);
                    selected = Math.max(0, selected - 1);
                }
                case SHOW -> console.show(selected);
                default -> {
                    return false;
                }
            }
        }
        refreshStats();
        return true;
    }

    @Override
    protected CustomPacketPayload analyticsPayload(NeroTechMachineBlockEntity machine) {
        return ControlConsolePayload.of(this.containerId, (ControlConsoleBlockEntity) machine, selected);
    }
}
