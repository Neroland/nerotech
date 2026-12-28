package za.co.neroland.nerotech.client.render;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerolandcore.client.hologram.HologramCache;
import za.co.neroland.nerolandcore.client.hologram.HologramStyle;
import za.co.neroland.nerolandcore.client.mesh.QuadMesh;

import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.machine.factory.ControlConsoleBlockEntity;

/** Outlines a line in the world after "Show me": the box around it, and the machines that hold it up. */
public class ControlConsoleRenderer
        implements BlockEntityRenderer<ControlConsoleBlockEntity, ControlConsoleRenderer.State> {

    private static final int RANGE = 96;
    private static final HologramCache<BlockPos> MESHES = new HologramCache<>(8);

    /** Per-frame state. */
    public static final class State extends BlockEntityRenderState {
        QuadMesh mesh = QuadMesh.EMPTY;
        float time;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public int getViewDistance() {
        return RANGE;
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    /** NeoForge frustum hook (inert elsewhere, so no {@code @Override}). */
    public AABB getRenderBoundingBox(ControlConsoleBlockEntity console) {
        AABB box = new AABB(console.getBlockPos());
        for (BlockPos pos : console.shown()) {
            box = box.minmax(new AABB(pos));
        }
        return box.inflate(1);
    }

    @Override
    public void extractRenderState(ControlConsoleBlockEntity console, State state, float partialTick, Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(console, state, partialTick, cameraPos, breakProgress);
        List<BlockPos> shown = console.shown();
        BlockPos home = console.getBlockPos();
        state.mesh = shown.size() < 2 ? QuadMesh.EMPTY
                : MESHES.get(home, shown.hashCode(), () -> outline(shown, home));
        state.time = console.getLevel() == null ? 0F : console.getLevel().getGameTime() % 24_000L + partialTick;
    }

    private static QuadMesh outline(List<BlockPos> shown, BlockPos home) {
        QuadMesh.Builder mesh = QuadMesh.builder(4096);
        BlockPos min = shown.get(0).subtract(home);
        BlockPos max = shown.get(1).subtract(home);
        mesh.edges(min.getX() - 0.05F, min.getY() - 0.05F, min.getZ() - 0.05F, max.getX() + 1.05F, max.getY() + 1.05F,
                max.getZ() + 1.05F, 0.06F, 0xC024D0DE);
        for (BlockPos pos : shown.subList(2, shown.size())) {
            BlockPos at = pos.subtract(home);
            mesh.box(at.getX() - 0.02F, at.getY() - 0.02F, at.getZ() - 0.02F, at.getX() + 1.02F, at.getY() + 1.02F,
                    at.getZ() + 1.02F, QuadMesh.ALL_FACES, 0x60FFB43A);
            mesh.edges(at.getX() - 0.03F, at.getY() - 0.03F, at.getZ() - 0.03F, at.getX() + 1.03F, at.getY() + 1.03F,
                    at.getZ() + 1.03F, 0.05F, 0xE0FFB43A);
        }
        return mesh.build();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState cameraState) {
        if (!state.mesh.isEmpty()) {
            int beat = NeroTechConfig.renderAnimationsEnabled() ? Math.round(190F + 60F * Mth.sin(state.time * 0.15F))
                    : 230;
            AssemblyStationRenderer.hologram(state.mesh, HologramStyle.steady(beat << 24 | 0xFFFFFF), poseStack,
                    collector);
        }
    }
}
