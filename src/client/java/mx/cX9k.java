package mx;

import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.nemo.helper.NemosHelper;
import org.lwjgl.glfw.GLFW;

@Mixin(Keyboard.class)
public class cX9k {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void onKey(long window, int key, int scancode, int action, int mods, CallbackInfo ci) {
        if (action == 1) {
            if (NemosHelper.isOpen() && key == GLFW.GLFW_KEY_ESCAPE) {
                NemosHelper.onKey(key);
                ci.cancel();
                return;
            }
            NemosHelper.onKey(key);
            if (NemosHelper.isOpen()) ci.cancel();
        }
    }
}
