package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitBundleBlockEntity;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitGeometry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitKind;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitVisualState;
import com.mojang.math.Quadrant;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/** One texture set and bounded mesh cache per resource reload, shared by the chunk builder threads. */
final class ConduitModels<M> {
    private static final CuboidFace.UVs FULL_FACE = new CuboidFace.UVs(0, 0, 16, 16);
    private static final ModelState IDENTITY = new ModelState() {};
    // Geometry is already shared by visual state. Do not retain every possible vertex in a second cache.
    private static final ModelBaker.Interner INTERNER = new ModelBaker.Interner() {
        public Vector3fc vector(Vector3fc vector) { return vector; }
        public BakedQuad.MaterialInfo materialInfo(BakedQuad.MaterialInfo material) { return material; }
    };
    private enum Texture { TUBE, COLLAR, ENDPOINT, ENDPOINT_INSERT, ENDPOINT_EXTRACT, ENDPOINT_BOTH }
    private static final ConduitKind[] KINDS = ConduitKind.values();
    private final Material.Baked[][] textures = new Material.Baked[KINDS.length][Texture.values().length];
    private final LinkedHashMap<ConduitFittings.Key, M> meshes = new LinkedHashMap<>(64, .75F, true);
    private final Function<ConduitFittings.Key, M> bake;

    ConduitModels(Function<String, Material.Baked> load, Function<ConduitFittings.Key, M> bake) {
        this.bake = bake;
        for (var kind : KINDS) for (var texture : Texture.values()) {
            String name = (kind.name() + "_" + texture.name()).toLowerCase(Locale.ROOT);
            textures[kind.ordinal()][texture.ordinal()] = load.apply(name);
        }
    }

    static ConduitVisualState snapshot(BlockAndTintGetter view, BlockPos position) {
        return view.getBlockEntity(position) instanceof ConduitBundleBlockEntity bundle
                ? bundle.visualState() : ConduitVisualState.EMPTY;
    }

    static ConduitFittings.Key key(BlockAndTintGetter view, BlockPos pos) {
        return ConduitFittings.inspect(view, pos, snapshot(view, pos));
    }

    synchronized M mesh(ConduitFittings.Key state) {
        M result = meshes.computeIfAbsent(state, bake);
        if (meshes.size() > 512) meshes.pollFirstEntry();
        return result;
    }

    Material.Baked particle(ConduitVisualState state, Material.Baked fallback) {
        for (var kind : KINDS) if (state.has(kind)) return textures[kind.ordinal()][Texture.TUBE.ordinal()];
        return fallback;
    }

    private static final Direction[] FACES = Direction.values();

    void emit(ConduitFittings.Key key, Consumer<BakedQuad> output) {
        var visual = key.visual();
        var parts = ConduitGeometry.parts(visual);
        for (var part : parts) {
            var info = material(visual, part);
            var bounds = part.bounds();
            var from = new Vector3f((float) bounds.minX, (float) bounds.minY, (float) bounds.minZ).mul(16);
            var to = new Vector3f((float) bounds.maxX, (float) bounds.maxY, (float) bounds.maxZ).mul(16);
            for (var face : FACES) {
                if (!ConduitGeometry.coveredTubeCap(part, face, parts))
                    output.accept(FaceBakery.bakeQuad(INTERNER, from, to, FULL_FACE, Quadrant.R0, info, face, IDENTITY, null));
            }
            if (part.role() == ConduitGeometry.Role.ENDPOINT && key.mount(part.side()) != 0)
                ConduitFittings.emit(key, part, info(part.kind(), Texture.TUBE), info(part.kind(), Texture.COLLAR), output);
        }
    }

    private BakedQuad.MaterialInfo info(ConduitKind kind, Texture texture) {
        var material = textures[kind.ordinal()][texture.ordinal()];
        return BakedQuad.MaterialInfo.of(material, material.sprite().contents().transparency(), -1, null, 0);
    }

    private BakedQuad.MaterialInfo material(ConduitVisualState state, ConduitGeometry.Part part) {
        Texture texture = switch (part.role()) {
            case TUBE -> Texture.TUBE;
            case HUB, COLLAR -> Texture.COLLAR;
            case ENDPOINT -> state.extracting(part.kind(), part.side())
                    ? state.inserting(part.kind(), part.side()) ? Texture.ENDPOINT_BOTH : Texture.ENDPOINT_EXTRACT
                    : state.inserting(part.kind(), part.side()) ? Texture.ENDPOINT_INSERT : Texture.ENDPOINT;
        };
        return info(part.kind(), texture);
    }
}
