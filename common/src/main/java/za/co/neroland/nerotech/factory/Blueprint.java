package za.co.neroland.nerotech.factory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A production line as a drawing: which blocks stand where, how each is turned and how each machine is
 * set. It never holds items, energy, a place in the world, or who drew it. Plain Java.
 *
 * <p>Cells are listed bottom up, which is the order the robots build in; the server and every client
 * walk the same list, so nothing about the order is sent.</p>
 *
 * @param name     what the player called it; empty until they do
 * @param sizeX    blocks from west to east as it was drawn
 * @param sizeY    blocks high
 * @param sizeZ    blocks from north to south as it was drawn
 * @param front    the side the player looked at it from: 0 south, 1 west, 2 north, 3 east
 * @param blocks   the different blocks, as {@code id} or {@code id[property=value,...]}
 * @param cells    every block of the line
 * @param settings the different machine settings
 */
public record Blueprint(String name, int sizeX, int sizeY, int sizeZ, int front, List<String> blocks,
        List<Cell> cells, List<Settings> settings) {

    /** The longest side a line may have on the ground, and its greatest height. */
    public static final int MAX_WIDTH = 32;
    public static final int MAX_HEIGHT = 16;
    /** The most blocks any server allows; {@code factoryMaxBlocks} can only lower it. */
    public static final int MAX_BLOCKS = 1024;
    public static final int MAX_NAME = 32;
    /** The most different blocks and settings; both are kept small so a code fits a packet. */
    public static final int MAX_KINDS = 256;

    /**
     * One block.
     *
     * @param block    its place in {@link Blueprint#blocks()}
     * @param settings its place in {@link Blueprint#settings()}, or -1
     */
    public record Cell(int x, int y, int z, int block, int settings) {
    }

    /** An item id in a slot: a filter, or one place of a crafting pattern. */
    public record SlotItem(int slot, String item) {
    }

    /**
     * How a machine is set.
     *
     * @param tuning  its preset, as Core's Configurator copies it
     * @param sides   the packed side modes of each channel, by channel name
     * @param filters real items its filter slots hold; they are on the list of materials
     * @param pattern the crafting pattern it repeats; a picture, so it costs nothing
     */
    public record Settings(int tuning, Map<String, Integer> sides, List<SlotItem> filters, List<SlotItem> pattern) {
        public Settings {
            sides = java.util.Collections.unmodifiableMap(new TreeMap<>(sides));
            filters = List.copyOf(filters);
            pattern = List.copyOf(pattern);
        }
    }

    public Blueprint {
        name = cleanName(name);
        blocks = List.copyOf(blocks);
        cells = List.copyOf(cells);
        settings = List.copyOf(settings);
    }

    public Blueprint withName(String newName) {
        return new Blueprint(newName, sizeX, sizeY, sizeZ, front, blocks, cells, settings);
    }

    /** Whether every number in it is within bounds; anything read from outside has to pass. */
    public boolean isValid() {
        if (sizeX < 1 || sizeX > MAX_WIDTH || sizeZ < 1 || sizeZ > MAX_WIDTH || sizeY < 1 || sizeY > MAX_HEIGHT
                || front < 0 || front > 3 || cells.isEmpty() || cells.size() > MAX_BLOCKS
                || blocks.size() > MAX_KINDS || settings.size() > MAX_KINDS) {
            return false;
        }
        int last = -1;
        for (Cell cell : cells) {
            if (cell.x < 0 || cell.x >= sizeX || cell.y < 0 || cell.y >= sizeY || cell.z < 0 || cell.z >= sizeZ
                    || cell.block < 0 || cell.block >= blocks.size()
                    || cell.settings < -1 || cell.settings >= settings.size()) {
                return false;
            }
            int index = index(cell);
            if (index <= last) {
                return false; // out of order, or two blocks in one place
            }
            last = index;
        }
        return true;
    }

    private int index(Cell cell) {
        return (cell.y * sizeZ + cell.z) * sizeX + cell.x;
    }

    /** Printable text of at most {@link #MAX_NAME} characters, without colour codes. */
    public static String cleanName(String raw) {
        StringBuilder out = new StringBuilder();
        if (raw != null) {
            raw.strip().codePoints().filter(c -> c != 0xA7 && !Character.isISOControl(c) && Character.isDefined(c)
                    && Character.getType(c) != Character.FORMAT && Character.getType(c) != Character.SURROGATE)
                    .limit(MAX_NAME).forEach(out::appendCodePoint);
        }
        while (out.length() > MAX_NAME) {
            out.setLength(out.offsetByCodePoints(out.length(), -1));
        }
        return out.toString().strip();
    }

    /** Collects a drawing block by block, sharing equal blocks and settings. Add cells in y, z, x order. */
    public static final class Builder {

        private final List<String> blocks = new ArrayList<>();
        private final List<Settings> settings = new ArrayList<>();
        private final List<Cell> cells = new ArrayList<>();

        public Builder add(int x, int y, int z, String block, Settings set) {
            cells.add(new Cell(x, y, z, place(blocks, block), set == null ? -1 : place(settings, set)));
            return this;
        }

        private static <T> int place(List<T> list, T value) {
            int at = list.indexOf(value);
            if (at < 0) {
                at = list.size();
                list.add(value);
            }
            return at;
        }

        public int size() {
            return cells.size();
        }

        /** The drawing, cut to the blocks that are in it; null when nothing is, or it is too big. */
        public Blueprint build(int front) {
            if (cells.isEmpty()) {
                return null;
            }
            int x0 = cells.stream().mapToInt(Cell::x).min().orElse(0);
            int y0 = cells.stream().mapToInt(Cell::y).min().orElse(0);
            int z0 = cells.stream().mapToInt(Cell::z).min().orElse(0);
            int x1 = cells.stream().mapToInt(Cell::x).max().orElse(0);
            int y1 = cells.stream().mapToInt(Cell::y).max().orElse(0);
            int z1 = cells.stream().mapToInt(Cell::z).max().orElse(0);
            List<Cell> moved = cells.stream()
                    .map(c -> new Cell(c.x - x0, c.y - y0, c.z - z0, c.block, c.settings)).toList();
            Blueprint made = new Blueprint("", x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1, front, blocks, moved, settings);
            return made.isValid() ? made : null;
        }
    }
}
