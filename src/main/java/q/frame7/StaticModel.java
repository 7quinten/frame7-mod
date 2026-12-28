package q.frame7;

import com.mojang.blaze3d.platform.Transparency;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.DecoratedPotRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public record StaticModel(List<BakedQuad> quads, Material.Baked particleMaterial, int materialFlags) implements BlockStateModel, BlockStateModelPart {
    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
        output.add(this);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable Direction direction) {
        return direction == null ? this.quads : List.of();
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }

    public static StaticModel chest(ModelPart root, Direction facing, TextureAtlasSprite sprite) {
        return new Builder(ChestRenderer.modelTransformation(facing).getMatrix())
            .add(root.getChild("bottom"), sprite, Direction.UP, 9.0F / 16.0F)
            .add(root.getChild("lid"), sprite, Direction.DOWN, Float.MAX_VALUE)
            .add(root.getChild("lock"), sprite)
            .build(sprite);
    }

    public static StaticModel pot(
        ModelPart body,
        ModelPart sides,
        Direction facing,
        TextureAtlasSprite base,
        TextureAtlasSprite front,
        TextureAtlasSprite back,
        TextureAtlasSprite left,
        TextureAtlasSprite right
    ) {
        return new Builder(DecoratedPotRenderer.modelTransformation(facing).getMatrix())
            .add(body.getChild("neck"), base)
            .add(body.getChild("top"), base)
            .add(body.getChild("bottom"), base)
            .add(sides.getChild("front"), front)
            .add(sides.getChild("back"), back)
            .add(sides.getChild("left"), left)
            .add(sides.getChild("right"), right)
            .build(base);
    }

    public static final class Builder {
        private final Matrix4fc transform;
        private final List<BakedQuad> quads = new ArrayList<>();

        public Builder(Matrix4fc transform) {
            this.transform = transform;
        }

        public Builder add(ModelPart part, TextureAtlasSprite sprite) {
            return this.add(part, sprite, null, Float.MAX_VALUE);
        }

        public Builder add(ModelPart part, TextureAtlasSprite sprite, @Nullable Direction skip, float maxY) {
            Transparency transparency = sprite.transparency();
            BakedQuad.MaterialInfo material = BakedQuad.MaterialInfo.of(new Material.Baked(sprite, false), transparency, -1, null, 0);
            part.visit(new PoseStack(), (pose, path, index, cube) -> {
                for (ModelPart.Polygon polygon : cube.polygons) {
                    if (isFlat(polygon.vertices())) {
                        continue;
                    }

                    Vector3f normal = pose.transformNormal(polygon.normal(), new Vector3f());
                    if (skip != null && Direction.getApproximateNearest(normal.x, normal.y, normal.z) == skip) {
                        continue;
                    }

                    this.quads.add(this.quad(polygon, pose, normal, sprite, material, maxY));
                }
            });
            return this;
        }

        private static boolean isFlat(ModelPart.Vertex[] v) {
            Vector3f a = new Vector3f(v[1].x() - v[0].x(), v[1].y() - v[0].y(), v[1].z() - v[0].z());
            Vector3f b = new Vector3f(v[3].x() - v[0].x(), v[3].y() - v[0].y(), v[3].z() - v[0].z());
            return a.cross(b).lengthSquared() < 1.0E-6F;
        }

        private BakedQuad quad(
            ModelPart.Polygon polygon, PoseStack.Pose pose, Vector3f normal, TextureAtlasSprite sprite, BakedQuad.MaterialInfo material, float maxY
        ) {
            ModelPart.Vertex[] vertices = polygon.vertices();
            Vector3f[] corners = new Vector3f[4];
            float[] u = new float[4];
            float[] v = new float[4];
            float bottom = Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                corners[i] = pose.pose().transformPosition(vertices[i].worldX(), vertices[i].worldY(), vertices[i].worldZ(), new Vector3f());
                u[i] = vertices[i].u();
                v[i] = vertices[i].v();
                bottom = Math.min(bottom, corners[i].y);
            }

            for (int i = 0; i < 4; i++) {
                if (corners[i].y <= maxY) {
                    continue;
                }

                int below = corners[(i + 1) & 3].y < corners[i].y ? (i + 1) & 3 : (i + 3) & 3;
                float keep = (maxY - bottom) / (corners[i].y - bottom);
                u[i] = u[below] + (u[i] - u[below]) * keep;
                v[i] = v[below] + (v[i] - v[below]) * keep;
                corners[i].y = maxY;
            }

            long[] uv = new long[4];
            Vector3fc[] out = new Vector3fc[4];
            for (int i = 0; i < 4; i++) {
                uv[i] = UVPair.pack(sprite.getU(u[i]), sprite.getV(v[i]));
                out[i] = this.transform.transformPosition(corners[i], new Vector3f());
            }

            Vector3f facing = this.transform.transformDirection(normal, new Vector3f());
            return new BakedQuad(
                out[0], out[1], out[2], out[3], uv[0], uv[1], uv[2], uv[3],
                Direction.getApproximateNearest(facing.x, facing.y, facing.z), material
            );
        }

        public StaticModel build(TextureAtlasSprite particle) {
            int flags = 0;
            for (BakedQuad quad : this.quads) {
                flags |= quad.materialInfo().flags();
            }

            return new StaticModel(List.copyOf(this.quads), new Material.Baked(particle, false), flags);
        }
    }
}
