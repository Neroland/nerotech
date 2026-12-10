package za.co.neroland.nerotech.platform;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;

import za.co.neroland.nerotech.fluid.GasFluid;

/**
 * Fabric {@link IFluidHelper}: Fabric has no {@code FluidType}, so the common
 * {@link GasFluid} is used unchanged. Registered via {@code META-INF/services}.
 */
public final class FabricFluidHelper implements IFluidHelper {

    @Override
    public Fluid createGasFluid(Identifier gas) {
        return new GasFluid(gas);
    }

    @Override
    public Fluid createLiquid(za.co.neroland.nerotech.fluid.NeroTechLiquid liquid, boolean source) {
        //? if >=26.4 {
        /*return new za.co.neroland.nerotech.fluid.NeroTechLiquidFluid(liquid,
                za.co.neroland.nerotech.fluid.NeroTechLiquidFluid.properties(liquid));
        *///?} else {
        return source ? new FabricLiquidFluid.Source(liquid) : new FabricLiquidFluid.Flowing(liquid);
        //?}
    }
}
