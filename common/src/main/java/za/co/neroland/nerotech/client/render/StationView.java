package za.co.neroland.nerotech.client.render;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.client.mesh.QuadMesh;

import za.co.neroland.nerotech.factory.BlueprintBlocks;
import za.co.neroland.nerotech.factory.LinePlan;
import za.co.neroland.nerotech.machine.factory.AssemblyStationBlockEntity;

/**
 * What one client shows of one Assembly Station: the hologram of the blocks still to come and the three robots. It looks
 * at the blocks that stand, so the server sends nothing for it, and everything here is a look: the server lays the blocks.
 */
final class StationView {

    static final int ROBOTS = 3;
    /** How long a robot's beam lasts, in ticks. */
    static final int BEAM = 7;

    private static final int CLEAR = 0;
    private static final int STANDS = 1;
    private static final int IN_THE_WAY = 2;
    private static final int UNKNOWN = 3;

    /** The most blocks a robot flies in a tick. */
    private static final double SPEED = 0.55;
    private static final float GAP = 0.03F;

    /** One robot; all places are in the world. */
    static final class Robot {
        double x;
        double y;
        double z;
        double lastX;
        double lastY;
        double lastZ;
        float yaw;
        float lastYaw;
        long beamUntil;
        double beamX;
        double beamY;
        double beamZ;
        int beamColour;
    }

    private final Robot[] robots = new Robot[ROBOTS];
    private String key = "";
    private byte[] cells = new byte[0];
    private QuadMesh ghost = QuadMesh.EMPTY;
    private long lastTick = Long.MIN_VALUE;
    private long nextLook;
    private int open;

    Robot robot(int index) {
        return this.robots[index];
    }

    QuadMesh ghost() {
        return this.ghost;
    }

    /** Whether a block of the line is still to come. */
    boolean unfinished() {
        return this.open > 0;
    }

    /** Once a tick, however many frames there are. */
    void tick(AssemblyStationBlockEntity station, Level level, @Nullable LinePlan plan) {
        long now = level.getGameTime();
        if (now == this.lastTick) {
            return;
        }
        boolean first = this.robots[0] == null || now - this.lastTick > 40;
        this.lastTick = now;
        if (!station.planKey().equals(this.key) || plan == null) {
            this.key = station.planKey();
            this.cells = new byte[plan == null ? 0 : plan.size()];
            this.ghost = QuadMesh.EMPTY;
            this.open = 0;
            this.nextLook = 0;
            if (plan != null) {
                look(level, plan, now, false);
            }
        } else if (now >= this.nextLook) {
            look(level, plan, now, station.isBuilding());
        }
        fly(station, plan, now, first);
    }

    // --- the hologram --------------------------------------------------------------------------------

    private void look(Level level, LinePlan plan, long now, boolean beams) {
        this.nextLook = now + (beams ? 3 : 10);
        boolean changed = this.ghost == QuadMesh.EMPTY;
        int left = 0;
        for (int i = 0; i < this.cells.length; i++) {
            BlockState wanted = plan.state(i);
            BlockPos at = plan.pos(i);
            byte is;
            if (wanted == null) {
                is = UNKNOWN;
            } else {
                BlockState there = level.getBlockState(at);
                is = BlueprintBlocks.same(there, wanted) ? STANDS : there.canBeReplaced() ? (byte) CLEAR : IN_THE_WAY;
            }
            if (is != this.cells[i]) {
                if (beams && is == STANDS) {
                    beam(at, wanted.getMapColor(level, at).col, now);
                }
                this.cells[i] = is;
                changed = true;
            }
            if (is == CLEAR) {
                left++;
            }
        }
        this.open = left;
        if (changed) {
            this.ghost = mesh(level, plan);
        }
    }

    private QuadMesh mesh(Level level, LinePlan plan) {
        Set<BlockPos> shown = new HashSet<>();
        for (int i = 0; i < this.cells.length; i++) {
            if (this.cells[i] == CLEAR || this.cells[i] == IN_THE_WAY) {
                shown.add(plan.pos(i));
            }
        }
        QuadMesh.Builder mesh = QuadMesh.builder(this.cells.length * 6 + 12);
        BlockPos min = plan.min();
        for (int i = 0; i < this.cells.length; i++) {
            BlockPos at = plan.pos(i);
            BlockState wanted = plan.state(i);
            if (wanted == null || !shown.contains(at)) {
                continue;
            }
            int faces = (shown.contains(at.below()) ? 0 : QuadMesh.DOWN) | (shown.contains(at.above()) ? 0 : QuadMesh.UP)
                    | (shown.contains(at.north()) ? 0 : QuadMesh.NORTH)
                    | (shown.contains(at.south()) ? 0 : QuadMesh.SOUTH)
                    | (shown.contains(at.west()) ? 0 : QuadMesh.WEST)
                    | (shown.contains(at.east()) ? 0 : QuadMesh.EAST);
            boolean blocked = this.cells[i] == IN_THE_WAY;
            // Something stands in the way: a red box just around it, so it is seen from outside.
            float gap = blocked ? -GAP : GAP;
            int colour = blocked ? 0x90FF4030 : 0x60000000 | wanted.getMapColor(level, at).col;
            float x = at.getX() - min.getX();
            float y = at.getY() - min.getY();
            float z = at.getZ() - min.getZ();
            mesh.box(x + gap, y + gap, z + gap, x + 1 - gap, y + 1 - gap, z + 1 - gap,
                    blocked ? QuadMesh.ALL_FACES : faces, colour);
        }
        BlockPos max = plan.max();
        if (!shown.isEmpty()) {
            mesh.edges(0, 0, 0, max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1,
                    0.03F, 0xA024D0DE);
        }
        return mesh.build();
    }

    // --- the robots ----------------------------------------------------------------------------------

    private void beam(BlockPos at, int colour, long now) {
        Robot nearest = null;
        double best = Double.MAX_VALUE;
        for (Robot robot : this.robots) {
            if (robot != null && robot.beamUntil <= now) {
                double away = Vec3.atCenterOf(at).distanceToSqr(robot.x, robot.y, robot.z);
                if (away < best) {
                    best = away;
                    nearest = robot;
                }
            }
        }
        if (nearest != null) {
            nearest.beamUntil = now + BEAM;
            nearest.beamX = at.getX() + 0.5;
            nearest.beamY = at.getY() + 0.5;
            nearest.beamZ = at.getZ() + 0.5;
            nearest.beamColour = colour;
        }
    }

    private void fly(AssemblyStationBlockEntity station, @Nullable LinePlan plan, long now, boolean first) {
        BlockPos home = station.getBlockPos();
        boolean working = station.isBuilding() && plan != null && this.open > 0;
        int from = 0;
        for (int i = 0; i < ROBOTS; i++) {
            // At home they sit in a row on the station's roof.
            double toX = home.getX() + 0.5;
            double toY = home.getY() + 1.0;
            double toZ = home.getZ() + 0.5;
            float side = (i - 1) * 0.3F;
            if (station.getBlockState().getValue(za.co.neroland.nerotech.machine.NeroTechMachineBlock.FACING).getAxis()
                    == net.minecraft.core.Direction.Axis.Z) {
                toX += side;
            } else {
                toZ += side;
            }
            if (working) {
                int cell = next(from);
                from = cell + 1;
                if (cell >= this.cells.length) {
                    cell = next(0);
                }
                BlockPos at = plan.pos(Math.min(cell, this.cells.length - 1));
                double turn = now * 0.03 + i * Math.PI * 2 / ROBOTS;
                toX = at.getX() + 0.5 + Math.cos(turn) * 1.6;
                toY = at.getY() + 1.9 + Math.sin(now * 0.1 + i) * 0.15;
                toZ = at.getZ() + 0.5 + Math.sin(turn) * 1.6;
            }
            Robot robot = this.robots[i];
            if (robot == null) {
                robot = this.robots[i] = new Robot();
            }
            if (first) {
                robot.x = toX;
                robot.y = toY;
                robot.z = toZ;
            }
            robot.lastX = robot.x;
            robot.lastY = robot.y;
            robot.lastZ = robot.z;
            robot.lastYaw = robot.yaw;
            double dx = toX - robot.x;
            double dy = toY - robot.y;
            double dz = toZ - robot.z;
            double away = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double share = away < 1.0E-4 ? 0 : Math.min(SPEED, away * 0.18) / away;
            robot.x += dx * share;
            robot.y += dy * share;
            robot.z += dz * share;
            boolean looks = robot.beamUntil > now;
            double lookX = looks ? robot.beamX - robot.x : dx;
            double lookZ = looks ? robot.beamZ - robot.z : dz;
            if (lookX * lookX + lookZ * lookZ > 0.01) {
                float wanted = (float) Math.toDegrees(Math.atan2(-lookX, -lookZ));
                robot.yaw += net.minecraft.util.Mth.wrapDegrees(wanted - robot.yaw) * 0.3F;
            }
        }
    }

    private int next(int from) {
        int i = from;
        while (i < this.cells.length && this.cells[i] != CLEAR) {
            i++;
        }
        return i;
    }
}
