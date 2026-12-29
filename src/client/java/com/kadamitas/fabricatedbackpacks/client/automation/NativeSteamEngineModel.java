package com.kadamitas.fabricatedbackpacks.client.automation;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.kadamitas.fabricatedbackpacks.client.render.ProfileCuboids;
import com.kadamitas.fabricatedbackpacks.registry.BackpackRegistry;
import net.minecraft.client.model.Model;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Unit;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.kadamitas.fabricatedbackpacks.client.render.ProfileCuboids.finite;
import static com.kadamitas.fabricatedbackpacks.client.render.ProfileCuboids.vector;

/** Original cuboids baked once per resource reload. Per-engine motion uses pose transforms. */
final class NativeSteamEngineModel {
    private static final Identifier PROFILE = BackpackRegistry.id("steam_engine_profiles.json");
    record MaterialGroup(Model<Unit> model, Identifier texture) {}
    final List<MaterialGroup> wheel, rod, piston, needle, coals;
    final float wheelX, wheelY, wheelZ, radius, rodLength, rodZ;
    final float dialX, dialY, dialZ, dialRest;

    private NativeSteamEngineModel(JsonObject profile) {
        if (!profile.get("phase_units").getAsString().equals("radians"))
            throw new IllegalArgumentException("Unsupported engine phase units");
        float[] center = vector(profile.getAsJsonArray("wheel_center"));
        wheelX = center[0]; wheelY = center[1]; wheelZ = center[2];
        radius = finite(profile, "crank_radius"); rodLength = finite(profile, "rod_length"); rodZ = finite(profile, "rod_z");
        if (radius <= 0 || rodLength <= radius || rodLength > 16) throw new IllegalArgumentException("Invalid engine linkage");
        JsonObject groups = profile.getAsJsonObject("groups");
        JsonObject materials = profile.getAsJsonObject("material_textures");
        wheel = bake(groups.getAsJsonArray("wheel"), materials);
        rod = bake(groups.getAsJsonArray("rod"), materials);
        piston = bake(groups.getAsJsonArray("piston"), materials);
        if (profile.get("schema").getAsInt() >= 2) {
            float[] pivot = vector(profile.getAsJsonArray("dial_pivot"));
            dialX = pivot[0]; dialY = pivot[1]; dialZ = pivot[2];
            dialRest = finite(profile, "dial_rest");
            needle = bake(groups.getAsJsonArray("needle"), materials);
            coals = bake(groups.getAsJsonArray("coals"), materials);
        } else {
            dialX = dialY = dialZ = dialRest = 0;
            needle = coals = List.of();
        }
    }

    static NativeSteamEngineModel load(ResourceManager resources) {
        return new NativeSteamEngineModel(ProfileCuboids.read(resources, PROFILE, 2));
    }

    private static List<MaterialGroup> bake(JsonArray parts, JsonObject materials) {
        var result = new ArrayList<MaterialGroup>();
        ProfileCuboids.bake(parts, Set.of(), null, (name, material) -> material).forEach((material, model) -> {
            if (!materials.has(material)) throw new IllegalArgumentException("Unknown engine material " + material);
            result.add(new MaterialGroup(model, ProfileCuboids.texture(materials.get(material).getAsString())));
        });
        return List.copyOf(result);
    }
}
