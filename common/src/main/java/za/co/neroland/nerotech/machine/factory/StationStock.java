package za.co.neroland.nerotech.machine.factory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerotech.factory.LinePlan;

/**
 * What an Assembly Station can build with: its own slots and the containers that touch it, but never a container that
 * is part of the line. Only plain items count, so a named or filled item is never used up as a building block.
 */
final class StationStock {

    /** A container and the side the station touches it on; no side for the station itself. */
    private record Shelf(Container container, @Nullable Direction side, int[] slots) {

        boolean gives(int slot, ItemStack stack) {
            return !stack.isEmpty() && plain(stack) && (side == null
                    || !(container instanceof WorldlyContainer sided) || sided.canTakeItemThroughFace(slot, stack, side));
        }
    }

    private final List<Shelf> shelves = new ArrayList<>();

    StationStock(ServerLevel level, AssemblyStationBlockEntity station, LinePlan plan) {
        shelves.add(new Shelf(station, null,
                IntStream.range(AssemblyStationBlockEntity.FIRST_STOCK, AssemblyStationBlockEntity.SLOTS).toArray()));
        for (Direction side : Direction.values()) {
            BlockPos beside = station.getBlockPos().relative(side);
            Container container = level.isLoaded(beside) && level.getBlockState(beside).hasBlockEntity()
                    && !plan.covers(beside) ? HopperBlockEntity.getContainerAt(level, beside) : null;
            if (container != null && !(container instanceof AssemblyStationBlockEntity)) {
                Direction face = side.getOpposite();
                shelves.add(new Shelf(container, face, container instanceof WorldlyContainer sided
                        ? sided.getSlotsForFace(face) : IntStream.range(0, container.getContainerSize()).toArray()));
            }
        }
    }

    private static boolean plain(ItemStack stack) {
        //? if >=1.20.5 {
        return stack.getComponentsPatch().isEmpty();
        //?} else {
        /*return !stack.hasTag();
        *///?}
    }

    /** How many of each item there are. */
    Map<Item, Integer> count() {
        Map<Item, Integer> out = new HashMap<>();
        // Both halves of a double chest are the same chest.
        Set<ItemStack> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Shelf shelf : shelves) {
            for (int slot : shelf.slots) {
                ItemStack stack = shelf.container.getItem(slot);
                if (shelf.gives(slot, stack) && seen.add(stack)) {
                    out.merge(stack.getItem(), stack.getCount(), Integer::sum);
                }
            }
        }
        return out;
    }

    /** Takes {@code count} of an item that {@link #count} says is there. */
    void take(Item item, int count) {
        int left = count;
        for (Shelf shelf : shelves) {
            for (int slot : shelf.slots) {
                ItemStack stack = shelf.container.getItem(slot);
                if (left > 0 && stack.is(item) && shelf.gives(slot, stack)) {
                    left -= shelf.container.removeItem(slot, Math.min(left, stack.getCount())).getCount();
                    shelf.container.setChanged();
                }
            }
        }
    }
}
