package com.aetherianartificer.switchboard.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
//? if >=1.21 {
import net.minecraft.core.HolderLookup;
//?}

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * What an operator chose for this world, for every stage (each value stored as JSON text), and which
 * stages have been through setup. Setup is tracked per stage, so a mod added later gets its own step.
 */
public class WorldSettingsData extends SavedData {
    public static final String FILE_ID = "switchboard";

    private static final String KEY_VALUES = "values";
    private static final String KEY_DONE = "setUp";

    private final Map<String, JsonElement> values = new LinkedHashMap<>();
    private final Set<String> done = new LinkedHashSet<>();
    private boolean created = true;

    public WorldSettingsData() {}

    public static WorldSettingsData get(MinecraftServer server) {
        //? if >=1.21 {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(WorldSettingsData::new, WorldSettingsData::load), FILE_ID);
        //?} else {
        /*return server.overworld().getDataStorage().computeIfAbsent(
                WorldSettingsData::load, WorldSettingsData::new, FILE_ID);
        *///?}
    }

    public Map<String, JsonElement> values() {
        return Collections.unmodifiableMap(values);
    }

    public void set(String key, JsonElement value) {
        values.put(key, value);
        setDirty();
    }

    public void remove(String key) {
        if (values.remove(key) != null) setDirty();
    }

    public void replaceAll(Map<String, JsonElement> next) {
        values.clear();
        values.putAll(next);
        setDirty();
    }

    /** True when this world had no Switchboard file before this session. */
    public boolean created() {
        return created;
    }

    public Set<String> setUp() {
        return Collections.unmodifiableSet(done);
    }

    public void markSetUp(Collection<String> stageIds) {
        if (done.addAll(stageIds)) setDirty();
    }

    //? if >=1.21 {
    public static WorldSettingsData load(CompoundTag tag, HolderLookup.Provider provider) {
    //?} else {
    /*public static WorldSettingsData load(CompoundTag tag) {
    *///?}
        WorldSettingsData data = new WorldSettingsData();
        data.created = false;
        CompoundTag stored = tag.getCompound(KEY_VALUES);
        for (String key : stored.getAllKeys()) {
            try {
                data.values.put(key, JsonParser.parseString(stored.getString(key)));
            } catch (RuntimeException ignored) {
                // A value that no longer parses reads as unset.
            }
        }
        ListTag list = tag.getList(KEY_DONE, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) data.done.add(list.getString(i));
        return data;
    }

    //? if >=1.21 {
    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
    //?} else {
    /*@Override
    public CompoundTag save(CompoundTag tag) {
    *///?}
        CompoundTag stored = new CompoundTag();
        values.forEach((key, value) -> stored.putString(key, value.toString()));
        tag.put(KEY_VALUES, stored);
        ListTag list = new ListTag();
        for (String id : done) list.add(StringTag.valueOf(id));
        tag.put(KEY_DONE, list);
        return tag;
    }
}
