package za.co.neroland.nerotech.factory;

/**
 * Where a {@link Blueprint} goes in the world. The line stands behind the Assembly Station, in the middle,
 * with the side it was drawn from towards the player in front of the station; turns and moves count from
 * there. Directions are numbered like Minecraft's: 0 south, 1 west, 2 north, 3 east. Plain Java.
 *
 * @param turns  quarter turns clockwise, 0 to 3
 * @param originX the lowest corner of the turned line
 * @param width  its size from west to east once turned
 * @param depth  its size from north to south once turned
 */
public record Placement(int turns, int originX, int originY, int originZ, int width, int height, int depth) {

    /** The furthest a line can be moved from its first place, in blocks along each axis. */
    public static final int MAX_MOVE = 32;

    /**
     * @param facing the way the station's front looks
     * @param extra  quarter turns the player added
     * @param right  blocks to the right, seen by somebody who looks at the station's front
     * @param away   blocks further behind the station
     */
    public static Placement behind(Blueprint blueprint, int stationX, int stationY, int stationZ, int facing,
            int extra, int right, int up, int away) {
        int turns = Math.floorMod(facing - blueprint.front() + extra, 4);
        boolean across = (turns & 1) == 1;
        int width = across ? blueprint.sizeZ() : blueprint.sizeX();
        int depth = across ? blueprint.sizeX() : blueprint.sizeZ();
        int back = (facing + 2) & 3;
        int rightHand = (back + 1) & 3;
        int x;
        int z;
        if ((back & 1) == 0) { // the line lies south or north of the station
            x = stationX - (width - 1) / 2;
            z = back == 0 ? stationZ + 1 : stationZ - depth;
        } else {
            z = stationZ - (depth - 1) / 2;
            x = back == 3 ? stationX + 1 : stationX - width;
        }
        x += stepX(rightHand) * right + stepX(back) * away;
        z += stepZ(rightHand) * right + stepZ(back) * away;
        return new Placement(turns, x, stationY + up, z, width, blueprint.sizeY(), depth);
    }

    private static int stepX(int direction) {
        return direction == 1 ? -1 : direction == 3 ? 1 : 0;
    }

    private static int stepZ(int direction) {
        return direction == 0 ? 1 : direction == 2 ? -1 : 0;
    }

    /** The world x of the drawing's column ({@code x}, {@code z}). */
    public int worldX(int x, int z) {
        return originX + switch (turns) {
            case 1 -> width - 1 - z;
            case 2 -> width - 1 - x;
            case 3 -> z;
            default -> x;
        };
    }

    /** The world z of the drawing's column ({@code x}, {@code z}). */
    public int worldZ(int x, int z) {
        return originZ + switch (turns) {
            case 1 -> x;
            case 2 -> depth - 1 - z;
            case 3 -> depth - 1 - x;
            default -> z;
        };
    }

    public int worldY(int y) {
        return originY + y;
    }

    public boolean contains(int x, int y, int z) {
        return x >= originX && x < originX + width && y >= originY && y < originY + height
                && z >= originZ && z < originZ + depth;
    }
}
