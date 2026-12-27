package za.co.neroland.nerotech.client.render;

import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerolandcore.client.hologram.HologramRenderer;
import za.co.neroland.nerolandcore.client.hologram.HologramStyle;
import za.co.neroland.nerolandcore.client.mesh.QuadMesh;

import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.factory.LinePlan;
import za.co.neroland.nerotech.machine.factory.AssemblyStationBlockEntity;

/** Draws an Assembly Station's three robots, their beams and the hologram of the line that is still to come. */
public class AssemblyStationRenderer
        implements BlockEntityRenderer<AssemblyStationBlockEntity, AssemblyStationRenderer.State> {

    private static final Identifier BODY = MachineRenderHelper.texture("assembly_robot");
    private static final int RANGE = 96;
    private static final float PX = 1F / 16F;

    private static final Map<AssemblyStationBlockEntity, StationView> VIEWS = new WeakHashMap<>();

    /** Per-frame state; places are relative to the station. */
    public static final class State extends BlockEntityRenderState {
        QuadMesh ghost = QuadMesh.EMPTY;
        QuadMesh beams = QuadMesh.EMPTY;
        float ghostX;
        float ghostY;
        float ghostZ;
        float ghostTall;
        float time;
        boolean working;
        /** x, y, z and yaw of every robot. */
        final float[] robots = new float[StationView.ROBOTS * 4];
        int shown;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public int getViewDistance() {
        return RANGE;
    }

    /** The robots and the hologram are seen while the station itself is behind the player. */
    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    /** NeoForge frustum hook (inert elsewhere, so no {@code @Override}). */
    public AABB getRenderBoundingBox(AssemblyStationBlockEntity station) {
        AABB box = new AABB(station.getBlockPos()).inflate(1.5);
        LinePlan plan = station.plan();
        return plan == null ? box : box.minmax(new AABB(plan.min()).minmax(new AABB(plan.max())).inflate(3));
    }

    @Override
    public void extractRenderState(AssemblyStationBlockEntity station, State state, float partialTick, Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(station, state, partialTick, cameraPos, breakProgress);
        state.ghost = QuadMesh.EMPTY;
        state.beams = QuadMesh.EMPTY;
        state.shown = 0;
        Level level = station.getLevel();
        if (level == null) {
            return;
        }
        LinePlan plan = station.plan();
        StationView view = VIEWS.computeIfAbsent(station, key -> new StationView());
        view.tick(station, level, plan);
        BlockPos home = station.getBlockPos();
        state.time = level.getGameTime() % 24_000L + partialTick;
        state.working = station.isBuilding() && view.unfinished();
        if (plan != null && station.showsHologram()) {
            state.ghost = view.ghost();
            state.ghostX = plan.min().getX() - home.getX();
            state.ghostY = plan.min().getY() - home.getY();
            state.ghostZ = plan.min().getZ() - home.getZ();
            state.ghostTall = plan.max().getY() - plan.min().getY() + 1F;
        }
        QuadMesh.Builder beams = null;
        for (int i = 0; i < StationView.ROBOTS; i++) {
            StationView.Robot robot = view.robot(i);
            float x = (float) (Mth.lerp((double) partialTick, robot.lastX, robot.x) - home.getX());
            float y = (float) (Mth.lerp((double) partialTick, robot.lastY, robot.y) - home.getY());
            float z = (float) (Mth.lerp((double) partialTick, robot.lastZ, robot.z) - home.getZ());
            state.robots[i * 4] = x;
            state.robots[i * 4 + 1] = y;
            state.robots[i * 4 + 2] = z;
            state.robots[i * 4 + 3] = Mth.rotLerp(partialTick, robot.lastYaw, robot.yaw);
            float left = robot.beamUntil - level.getGameTime() - partialTick;
            if (left > 0 && NeroTechConfig.renderAnimationsEnabled()) {
                if (beams == null) {
                    beams = QuadMesh.builder(3 * (4 + 6));
                }
                int alpha = Math.round(200 * Math.min(1F, left / StationView.BEAM));
                beam(beams, x, y + 2 * PX, z, (float) (robot.beamX - home.getX()), (float) (robot.beamY - home.getY()),
                        (float) (robot.beamZ - home.getZ()), alpha);
            }
        }
        state.shown = StationView.ROBOTS;
        if (beams != null) {
            state.beams = beams.build();
        }
    }

    /** Two crossed ribbons, seen from both sides, and a glow around the block that was just laid. */
    private static void beam(QuadMesh.Builder mesh, float x0, float y0, float z0, float x1, float y1, float z1,
            int alpha) {
        int colour = alpha << 24 | MachineRenderHelper.PLASMA_RGB;
        float w = 0.035F;
        ribbon(mesh, x0, y0, z0, x1, y1, z1, 0, w, 0, colour);
        ribbon(mesh, x0, y0, z0, x1, y1, z1, w, 0, w, colour);
        float r = 0.53F;
        mesh.box(x1 - r, y1 - r, z1 - r, x1 + r, y1 + r, z1 + r, QuadMesh.ALL_FACES,
                alpha / 3 << 24 | MachineRenderHelper.PLASMA_RGB);
    }

    private static void ribbon(QuadMesh.Builder mesh, float x0, float y0, float z0, float x1, float y1, float z1,
            float wx, float wy, float wz, int colour) {
        mesh.quad(x0 + wx, y0 + wy, z0 + wz, x0 - wx, y0 - wy, z0 - wz, x1 - wx, y1 - wy, z1 - wz, x1 + wx, y1 + wy,
                z1 + wz, colour);
        mesh.quad(x1 + wx, y1 + wy, z1 + wz, x1 - wx, y1 - wy, z1 - wz, x0 - wx, y0 - wy, z0 - wz, x0 + wx, y0 + wy,
                z0 + wz, colour);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState cameraState) {
        for (int i = 0; i < state.shown; i++) {
            poseStack.pushPose();
            poseStack.translate(state.robots[i * 4], state.robots[i * 4 + 1], state.robots[i * 4 + 2]);
            //? if >=26.3 {
            poseStack.rotate(Axis.YP.rotationDegrees(state.robots[i * 4 + 3]));
            //?} else {
            /*poseStack.mulPose(Axis.YP.rotationDegrees(state.robots[i * 4 + 3]));
            *///?}
            float spin = NeroTechConfig.renderAnimationsEnabled() && state.working ? state.time * 0.9F + i : 0F;
            int eye = state.working ? MachineRenderHelper.PLASMA_RGB : MachineRenderHelper.TEAL_RGB;
            collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityCutout(BODY),
                    (pose, c) -> body(c, pose, spin));
            collector.order(1).submitCustomGeometry(poseStack, RenderTypes.entityCutout(MachineRenderHelper.LAMP_TEX),
                    (pose, c) -> MachineRenderHelper.box(c, pose, MachineRenderHelper.FULL_BRIGHT, eye,
                            -1 * PX, 1.4F * PX, -2.4F * PX, PX, 2.6F * PX, -1.9F * PX));
            poseStack.popPose();
        }
        if (!state.ghost.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(state.ghostX, state.ghostY, state.ghostZ);
            hologram(state.ghost, NeroTechConfig.renderAnimationsEnabled()
                    ? HologramStyle.sweeping(0xE6FFFFFF, 0F, state.ghostTall, state.time, 90F)
                    : HologramStyle.steady(0xD0FFFFFF), poseStack, collector);
            poseStack.popPose();
        }
        if (!state.beams.isEmpty()) {
            hologram(state.beams, HologramStyle.steady(0xFFFFFFFF), poseStack, collector);
        }
    }

    static void hologram(QuadMesh mesh, HologramStyle style, PoseStack pose, SubmitNodeCollector collector) {
        //? if >=1.21.9 {
        HologramRenderer.submit(mesh, style, HologramRenderer.PLAIN, pose, collector);
        //?} else {
        /*HologramRenderer.submit(mesh, style, HologramRenderer.PLAIN, pose, collector.buffers());
        *///?}
    }

    /** A small flyer: a round-shouldered body, a claw under it and four rotors on short arms. It stands on y 0. */
    private static void body(VertexConsumer c, PoseStack.Pose pose, float spin) {
        int light = MachineRenderHelper.FULL_BRIGHT;
        MachineRenderHelper.box(c, pose, light, -2 * PX, 1 * PX, -2 * PX, 2 * PX, 3.2F * PX, 2 * PX);
        MachineRenderHelper.box(c, pose, light, 0x9FB2C4, -0.6F * PX, 0, -0.6F * PX, 0.6F * PX, PX, 0.6F * PX);
        for (int i = 0; i < 4; i++) {
            float sx = (i & 1) == 0 ? -1 : 1;
            float sz = (i & 2) == 0 ? -1 : 1;
            float x = sx * 2.6F * PX;
            float z = sz * 2.6F * PX;
            MachineRenderHelper.box(c, pose, light, 0x5A6B7D, Math.min(x, sx * 1.6F * PX), 2.6F * PX,
                    Math.min(z, sz * 1.6F * PX), Math.max(x, sx * 1.6F * PX), 3 * PX, Math.max(z, sz * 1.6F * PX));
            // A rotor is one thin blade, turned by the time; at rest it lies along the arm.
            float turn = (sx * sz > 0 ? spin : -spin) + 0.785F * sx * sz;
            float bx = Mth.cos(turn) * 1.5F * PX;
            float bz = Mth.sin(turn) * 1.5F * PX;
            float wx = -bz * 0.25F;
            float wz = bx * 0.25F;
            float y = 3.4F * PX;
            MachineRenderHelper.face(c, pose, light, 0xCFEFF5, 0, 1, 0, x - bx - wx, y, z - bz - wz, 0, 0,
                    x - bx + wx, y, z - bz + wz, 0, 1, x + bx + wx, y, z + bz + wz, 1, 1, x + bx - wx, y, z + bz - wz,
                    1, 0);
        }
    }
}
