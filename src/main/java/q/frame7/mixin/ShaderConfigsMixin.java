package q.frame7.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import q.frame7.Instanced;
import q.frame7.MergedFaces;
import q.frame7.TerrainTexture;

@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$Configs")
public abstract class ShaderConfigsMixin {
    @ModifyReturnValue(method = "getShader", at = @At("RETURN"))
    private String frame7$ownShader(String source, Identifier id, ShaderType type) {
        if (source != null && type == ShaderType.FRAGMENT && id.equals(MergedFaces.SHADER)) {
            source = TerrainTexture.patch(source);
        }

        if (source != null && MergedFaces.on() && id.equals(MergedFaces.SHADER)) {
            return MergedFaces.patch(source, type == ShaderType.VERTEX);
        }

        return source != null ? source : Instanced.source((ShaderSource) (Object) this, id, type);
    }
}
