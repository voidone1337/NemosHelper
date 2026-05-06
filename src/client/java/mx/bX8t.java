package mx;

import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.nemo.helper.NemosHelper;

@Mixin(Mouse.class)
public class bX8t {
    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void onBtn(long window, int button, int action, int mods, CallbackInfo ci) {
        if (NemosHelper.onMouse(button, action)) ci.cancel();
    }

    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void onScroll(long window, double h, double v, CallbackInfo ci) {
        if (NemosHelper.isOpen()) ci.cancel();
    }
}
