package vexpath.mc.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read access to VexNav.Field (package-private final class: vexbot.nav.VexNav$Field). Read-only, no behaviour change. */
@Mixin(targets = "vexbot.nav.VexNav$Field", remap = false)
public interface VexNavFieldAccess {
    @Accessor(value = "dist", remap = false) int[] vexpath$dist();
    @Accessor(value = "next", remap = false) int[] vexpath$next();
    @Accessor(value = "cls", remap = false) byte[] vexpath$cls();
    @Accessor(value = "ox", remap = false) int vexpath$ox();
    @Accessor(value = "oy", remap = false) int vexpath$oy();
    @Accessor(value = "oz", remap = false) int vexpath$oz();
    @Accessor(value = "h", remap = false) int vexpath$h();
    @Accessor(value = "goal", remap = false) BlockPos vexpath$goal();
    @Accessor(value = "level", remap = false) ServerLevel vexpath$level();
    @Accessor(value = "builtTick", remap = false) long vexpath$builtTick();
}
