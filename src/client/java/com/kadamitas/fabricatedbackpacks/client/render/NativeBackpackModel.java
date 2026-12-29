package com.kadamitas.fabricatedbackpacks.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.kadamitas.fabricatedbackpacks.domain.BackpackTier;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Unit;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.kadamitas.fabricatedbackpacks.client.render.ProfileCuboids.finite;
import static com.kadamitas.fabricatedbackpacks.client.render.ProfileCuboids.vector;

/** Baked per resource reload. Worn bags use one batch per material and placed bags have two hinges. */
record NativeBackpackModel(List<MaterialGroup> groups, List<MaterialGroup> buckles,
                           WearTransform wear, Hinge flapHinge, Hinge buckleHinge) {
    private static final Identifier PROFILES = BackpackRegistry.id("backpack_profiles.json");
    private static final Set<String> MATERIALS = Set.of("body", "trim", "lining", "pocket", "canvas", "fittings");

    void applyWearTransform(PoseStack poses, boolean armored) {
        poses.translate(wear.x / 16F, wear.y / 16F, (wear.z + (armored ? wear.armorClearance : 0)) / 16F);
        poses.scale(wear.scaleX, wear.scaleY, wear.scaleZ);
    }

    void submitWorn(PoseStack poses, SubmitNodeCollector collector, int light,
                    LivingEntityRenderState state, BackpackVisualState visual) {
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0);
        for (MaterialGroup group : groups) {
            collector.submitModel(group.model(), Unit.INSTANCE, poses, RenderTypes.entityCutout(group.texture()),
                    light, overlay, group.color(visual), null, state.outlineColor);
        }
    }

    void applyFlapTransform(PoseStack poses, float openness) {
        flapHinge.rotate(poses, openness);
    }

    void releaseBuckles(PoseStack poses, float openness) {
        // The tabs swing out first, then settle against the lifted flap. Reversing is continuous.
        float remaining = 1 - openness;
        buckleHinge.rotate(poses, 6.75F * openness * remaining * remaining);
    }

    static Map<BackpackTier, NativeBackpackModel> load(ResourceManager resources) {
        return load(resources, false);
    }

    static Map<BackpackTier, NativeBackpackModel> loadFlaps(ResourceManager resources) {
        return load(resources, true);
    }

    private static Map<BackpackTier, NativeBackpackModel> load(ResourceManager resources, boolean flapOnly) {
        var document = ProfileCuboids.read(resources, PROFILES, 1);
        var coordinateMap = document.getAsJsonObject("source_to_player_body");
        for (float sign : vector(coordinateMap.getAsJsonArray("axis_sign")))
            if (sign != -1) throw new IllegalArgumentException("Unsupported backpack coordinate axis");
        float[] offset = vector(coordinateMap.getAsJsonArray("offset"));
        var wear = WearTransform.read(document.getAsJsonObject("wear_transform"));
        var flapHinge = Hinge.read(document.getAsJsonObject("flap_hinge"));
        var buckleHinge = document.has("buckle_hinge") ? Hinge.read(document.getAsJsonObject("buckle_hinge")) : null;
        var models = new EnumMap<BackpackTier, NativeBackpackModel>(BackpackTier.class);
        for (var value : document.getAsJsonArray("tiers")) {
            var profile = value.getAsJsonObject();
            var tier = BackpackTier.byId(profile.get("id").getAsString())
                    .orElseThrow(() -> new IllegalArgumentException("Unknown backpack visual tier"));
            var moving = names(profile.getAsJsonArray("flap_parts"));
            if (!moving.containsAll(Set.of("flap_top", "flap_lip")) || moving.size() > 40)
                throw new IllegalArgumentException("Incomplete or excessive flap geometry");
            var tabs = buckleHinge == null ? Set.<String>of() : names(profile.getAsJsonArray("buckle_parts"));
            if (!moving.containsAll(tabs)) throw new IllegalArgumentException("Buckles must belong to the flap");
            var meshes = ProfileCuboids.bake(profile.getAsJsonArray("parts"), flapOnly ? moving : Set.of(),
                    flapOnly ? null : offset, (name, material) -> new Batch(material, flapOnly && tabs.contains(name)));
            var groups = new ArrayList<MaterialGroup>();
            var buckles = new ArrayList<MaterialGroup>();
            meshes.forEach((key, model) -> {
                String material = key.material;
                if (!MATERIALS.contains(material)) throw new IllegalArgumentException("Unknown backpack material " + material);
                int tint = document.getAsJsonObject("material_tints").get(material).getAsInt();
                if (tint < -1 || tint > 1) throw new IllegalArgumentException("Invalid backpack material tint");
                String texture = material.equals("fittings") ? profile.get("fittings_texture").getAsString()
                        : document.getAsJsonObject("material_textures").get(material).getAsString();
                (key.buckle ? buckles : groups).add(new MaterialGroup(model, ProfileCuboids.texture(texture), tint));
            });
            var model = new NativeBackpackModel(List.copyOf(groups), List.copyOf(buckles), wear, flapHinge, buckleHinge);
            if (models.put(tier, model) != null) throw new IllegalArgumentException("Duplicate tier " + tier.id());
        }
        if (models.size() != BackpackTier.values().length) throw new IllegalArgumentException("Missing backpack tier");
        return Map.copyOf(models);
    }

    private static Set<String> names(JsonArray parts) {
        var names = new HashSet<String>();
        for (var part : parts) if (!names.add(part.getAsString())) throw new IllegalArgumentException("Repeated flap part");
        return names;
    }

    private record Batch(String material, boolean buckle) {}

    record MaterialGroup(Model<Unit> model, Identifier texture, int tintIndex) {
        int color(BackpackVisualState state) {
            return switch (tintIndex) {
                case 0 -> state.bodyColor();
                case 1 -> state.trimColor();
                default -> -1;
            };
        }
    }

    private record WearTransform(float x, float y, float z, float scaleX, float scaleY, float scaleZ, float armorClearance) {
        static WearTransform read(JsonObject transform) {
            float[] translate = vector(transform.getAsJsonArray("translation_pixels"));
            float[] scale = vector(transform.getAsJsonArray("scale"));
            float clearance = finite(transform, "armor_clearance_pixels");
            for (float x : translate) if (Math.abs(x) > 16F) throw new IllegalArgumentException("Invalid torso offset");
            for (float x : scale) if (x < .1F || x > 2F) throw new IllegalArgumentException("Invalid torso scale");
            if (clearance < 0F || clearance > 4F) throw new IllegalArgumentException("Invalid backpack armor clearance");
            return new WearTransform(translate[0], translate[1], translate[2], scale[0], scale[1], scale[2], clearance);
        }
    }

    private record Hinge(float x, float y, float z, float closedAngle, float openAngle) {
        static Hinge read(JsonObject hinge) {
            float[] pivot = vector(hinge.getAsJsonArray("origin"));
            float closed = finite(hinge, "closed_angle"), open = finite(hinge, "open_angle");
            if (!hinge.get("axis").getAsString().equals("x") || closed < -45 || closed > 45 || open < closed || open > 90)
                throw new IllegalArgumentException("Invalid backpack hinge");
            for (float x : pivot) if (x < -16 || x > 32) throw new IllegalArgumentException("Invalid hinge position");
            return new Hinge(pivot[0], pivot[1], pivot[2], closed, open);
        }

        void rotate(PoseStack poses, float progress) {
            float angle = closedAngle + (openAngle - closedAngle) * progress;
            if (angle == 0) return;
            poses.translate(x / 16F, y / 16F, z / 16F);
            poses.rotate(Axis.XP.rotationDegrees(angle));
            poses.translate(-x / 16F, -y / 16F, -z / 16F);
        }
    }
}
