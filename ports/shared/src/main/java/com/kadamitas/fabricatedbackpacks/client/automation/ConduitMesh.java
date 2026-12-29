package com.kadamitas.fabricatedbackpacks.client.automation;

import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitGeometry;
import com.kadamitas.fabricatedbackpacks.automation.conduit.ConduitVisualState;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Chunk meshes are keyed by the immutable public snapshot and expire on each model reload. */
public final class ConduitMesh {
    private final LinkedHashMap<ConduitVisualState, List<BakedQuad>> cache = new LinkedHashMap<>(64, .75F, true);
    private final FaceBakery bakery = new FaceBakery();

    public synchronized List<BakedQuad> quads(ConduitVisualState state) {
        var hit = cache.get(state);
        if (hit != null) return hit;
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var parts = ConduitGeometry.parts(state);
        var output = new ArrayList<BakedQuad>();
        for (var part : parts) {
            String role = switch (part.role()) {
                case TUBE -> "tube";
                case HUB, COLLAR -> "collar";
                case ENDPOINT -> state.extracting(part.kind(), part.side())
                        ? state.inserting(part.kind(), part.side()) ? "endpoint_both" : "endpoint_extract"
                        : state.inserting(part.kind(), part.side()) ? "endpoint_insert" : "endpoint";
            };
            String path = "block/automation/" + part.kind().name().toLowerCase(Locale.ROOT) + "_" + role;
            var sprite = atlas.apply(BackpackRegistry.id(path));
            var b = part.bounds();
            var from = new Vector3f((float)b.minX, (float)b.minY, (float)b.minZ).mul(16);
            var to = new Vector3f((float)b.maxX, (float)b.maxY, (float)b.maxZ).mul(16);
            for (var face : Direction.values()) {
                if (ConduitGeometry.coveredTubeCap(part, face, parts)) continue;
                var layer = new BlockElementFace(null, -1, path, new BlockFaceUV(new float[]{0, 0, 16, 16}, 0));
                output.add(bakery.bakeQuad(from, to, layer, sprite, face, BlockModelRotation.X0_Y0, null, true));
            }
        }
        if (cache.size() >= 512) cache.pollFirstEntry();
        var baked = List.copyOf(output);
        cache.put(state, baked);
        return baked;
    }
}
