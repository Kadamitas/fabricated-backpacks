package com.kadamitas.fabricatedbackpacks.upgrade;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.TagKey;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** Item and liquid filters share the any/all choice but always read tags from the candidate's registry. */
public record FilterTags(Set<String> ids, boolean all) {
    public static final int LIMIT = 64;

    public static FilterTags read(CompoundTag settings, String prefix) {
        return new FilterTags(Arrays.stream(settings.getStringOr(prefix + "tags", "").split(","))
                .map(String::trim).filter(text -> !text.isEmpty()).collect(Collectors.toUnmodifiableSet()),
                settings.getStringOr(prefix + "tag_match", "ANY").equals("ALL"));
    }

    public boolean matches(Holder<?> candidate) {
        var matches = candidate.tags().map(TagKey::location).filter(id -> ids.contains(id.toString()));
        return all ? matches.count() == ids.size() : matches.findAny().isPresent();
    }
}
