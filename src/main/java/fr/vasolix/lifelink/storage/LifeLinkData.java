package fr.vasolix.lifelink.storage;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class LifeLinkData extends WorldSavedData {
    private static final String DATA_NAME = "lifelink_groups";

    private final Map<String, LinkedHashSet<LinkedPlayer>> groups = new LinkedHashMap<String, LinkedHashSet<LinkedPlayer>>();

    public LifeLinkData() {
        super(DATA_NAME);
    }

    public LifeLinkData(String name) {
        super(name);
    }

    public static LifeLinkData get(MinecraftServer server) {
        WorldServer world = server.getWorld(0);
        MapStorage storage = world.getMapStorage();
        LifeLinkData data = (LifeLinkData) storage.getOrLoadData(LifeLinkData.class, DATA_NAME);

        if (data == null) {
            data = new LifeLinkData();
            storage.setData(DATA_NAME, data);
        }

        return data;
    }

    public boolean createGroup(String groupName) {
        String normalized = normalizeGroupName(groupName);
        if (groups.containsKey(normalized)) {
            return false;
        }

        groups.put(normalized, new LinkedHashSet<LinkedPlayer>());
        markDirty();
        return true;
    }

    public boolean deleteGroup(String groupName) {
        LinkedHashSet<LinkedPlayer> removed = groups.remove(normalizeGroupName(groupName));
        if (removed == null) {
            return false;
        }

        markDirty();
        return true;
    }

    public boolean hasGroup(String groupName) {
        return groups.containsKey(normalizeGroupName(groupName));
    }

    public void addPlayer(String groupName, UUID uuid, String name) {
        String normalized = normalizeGroupName(groupName);
        LinkedHashSet<LinkedPlayer> players = groups.get(normalized);
        if (players == null) {
            return;
        }

        players.remove(new LinkedPlayer(uuid, name));
        players.add(new LinkedPlayer(uuid, name));
        markDirty();
    }

    public boolean unlinkPlayer(UUID uuid) {
        boolean removed = false;
        for (Set<LinkedPlayer> players : groups.values()) {
            removed = players.remove(new LinkedPlayer(uuid, "")) || removed;
        }

        if (removed) {
            markDirty();
        }

        return removed;
    }

    public String getGroupForPlayer(UUID uuid) {
        for (Map.Entry<String, LinkedHashSet<LinkedPlayer>> entry : groups.entrySet()) {
            if (entry.getValue().contains(new LinkedPlayer(uuid, ""))) {
                return entry.getKey();
            }
        }

        return null;
    }

    public Set<LinkedPlayer> getPlayers(String groupName) {
        LinkedHashSet<LinkedPlayer> players = groups.get(normalizeGroupName(groupName));
        if (players == null) {
            return null;
        }

        return Collections.unmodifiableSet(new LinkedHashSet<LinkedPlayer>(players));
    }

    public Map<String, Set<LinkedPlayer>> getGroups() {
        Map<String, Set<LinkedPlayer>> copy = new LinkedHashMap<String, Set<LinkedPlayer>>();
        for (Map.Entry<String, LinkedHashSet<LinkedPlayer>> entry : groups.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableSet(new LinkedHashSet<LinkedPlayer>(entry.getValue())));
        }

        return Collections.unmodifiableMap(copy);
    }

    public Set<String> getGroupNames() {
        return Collections.unmodifiableSet(new LinkedHashSet<String>(groups.keySet()));
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        groups.clear();
        NBTTagList groupList = nbt.getTagList("groups", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < groupList.tagCount(); i++) {
            NBTTagCompound groupTag = groupList.getCompoundTagAt(i);
            String groupName = normalizeGroupName(groupTag.getString("name"));
            LinkedHashSet<LinkedPlayer> players = new LinkedHashSet<LinkedPlayer>();

            NBTTagList playerList = groupTag.getTagList("players", Constants.NBT.TAG_COMPOUND);
            for (int j = 0; j < playerList.tagCount(); j++) {
                NBTTagCompound playerTag = playerList.getCompoundTagAt(j);
                try {
                    UUID uuid = UUID.fromString(playerTag.getString("uuid"));
                    String name = playerTag.getString("name");
                    players.add(new LinkedPlayer(uuid, name));
                } catch (IllegalArgumentException ignored) {
                    // Ignore broken entries so one bad UUID does not corrupt all groups.
                }
            }

            groups.put(groupName, players);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        NBTTagList groupList = new NBTTagList();
        for (Map.Entry<String, LinkedHashSet<LinkedPlayer>> entry : groups.entrySet()) {
            NBTTagCompound groupTag = new NBTTagCompound();
            groupTag.setString("name", entry.getKey());

            NBTTagList playerList = new NBTTagList();
            for (LinkedPlayer player : entry.getValue()) {
                NBTTagCompound playerTag = new NBTTagCompound();
                playerTag.setString("uuid", player.uuid.toString());
                playerTag.setString("name", player.name);
                playerList.appendTag(playerTag);
            }

            groupTag.setTag("players", playerList);
            groupList.appendTag(groupTag);
        }

        compound.setTag("groups", groupList);
        return compound;
    }

    private String normalizeGroupName(String groupName) {
        return groupName.trim().toLowerCase();
    }

    public static class LinkedPlayer {
        public final UUID uuid;
        public final String name;

        public LinkedPlayer(UUID uuid, String name) {
            this.uuid = uuid;
            this.name = name;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof LinkedPlayer)) {
                return false;
            }

            LinkedPlayer other = (LinkedPlayer) obj;
            return uuid.equals(other.uuid);
        }

        @Override
        public int hashCode() {
            return uuid.hashCode();
        }
    }
}
