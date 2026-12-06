package vexpath.mc.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Read access to VexNav's published field list (a CopyOnWriteArrayList: safe to iterate from the server thread). */
@Mixin(targets = "vexbot.nav.VexNav", remap = false)
public interface VexNavStatics {
    @Accessor(value = "FIELDS", remap = false)
    static List<?> vexpath$fields() {
        throw new AssertionError("replaced by Mixin");
    }
}
