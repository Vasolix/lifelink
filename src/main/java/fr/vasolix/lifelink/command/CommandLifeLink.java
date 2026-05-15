package fr.vasolix.lifelink.command;

import com.mojang.authlib.GameProfile;
import fr.vasolix.lifelink.storage.LifeLinkData;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class CommandLifeLink extends CommandBase {
    @Override
    public String getName() {
        return "lifelink";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/lifelink <create|add|unlink|delete|list>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return sender.canUseCommand(getRequiredPermissionLevel(), getName());
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new WrongUsageException(getUsage(sender));
        }

        LifeLinkData data = LifeLinkData.get(server);
        String action = args[0].toLowerCase();

        if ("create".equals(action)) {
            requireArgs(args, 2, "/lifelink create <groupe>");
            createGroup(sender, data, args[1]);
            return;
        }

        if ("add".equals(action)) {
            requireArgs(args, 3, "/lifelink add <groupe> <joueur> [joueur...]");
            addPlayers(server, sender, data, args);
            return;
        }

        if ("unlink".equals(action) || "delier".equals(action)) {
            requireArgs(args, 2, "/lifelink unlink <joueur>");
            unlinkPlayer(server, sender, data, args[1]);
            return;
        }

        if ("delete".equals(action) || "removegroup".equals(action)) {
            requireArgs(args, 2, "/lifelink delete <groupe>");
            deleteGroup(sender, data, args[1]);
            return;
        }

        if ("list".equals(action)) {
            listGroups(sender, data, args.length >= 2 ? args[1] : null);
            return;
        }

        throw new WrongUsageException(getUsage(sender));
    }

    private void createGroup(ICommandSender sender, LifeLinkData data, String groupName) throws CommandException {
        if (!data.createGroup(groupName)) {
            throw new CommandException("Le groupe '" + groupName + "' existe deja.");
        }

        sender.sendMessage(new TextComponentString("Groupe LifeLink cree : " + groupName));
    }

    private void addPlayers(MinecraftServer server, ICommandSender sender, LifeLinkData data, String[] args) throws CommandException {
        String groupName = args[1];
        if (!data.hasGroup(groupName)) {
            throw new CommandException("Le groupe '" + groupName + "' n'existe pas.");
        }

        List<String> added = new ArrayList<String>();
        for (int i = 2; i < args.length; i++) {
            PlayerIdentity identity = resolvePlayer(server, args[i]);
            String previousGroup = data.getGroupForPlayer(identity.uuid);
            if (previousGroup != null && !previousGroup.equalsIgnoreCase(groupName)) {
                data.unlinkPlayer(identity.uuid);
            }

            data.addPlayer(groupName, identity.uuid, identity.name);
            added.add(identity.name);
        }

        sender.sendMessage(new TextComponentString("Ajoute au groupe '" + groupName + "' : " + joinNames(added)));
    }

    private void unlinkPlayer(MinecraftServer server, ICommandSender sender, LifeLinkData data, String playerName) throws CommandException {
        PlayerIdentity identity = resolvePlayer(server, playerName);
        String previousGroup = data.getGroupForPlayer(identity.uuid);
        if (previousGroup == null) {
            throw new CommandException(identity.name + " n'est dans aucun groupe LifeLink.");
        }

        data.unlinkPlayer(identity.uuid);
        sender.sendMessage(new TextComponentString(identity.name + " n'est plus lie au groupe '" + previousGroup + "'."));
    }

    private void deleteGroup(ICommandSender sender, LifeLinkData data, String groupName) throws CommandException {
        if (!data.deleteGroup(groupName)) {
            throw new CommandException("Le groupe '" + groupName + "' n'existe pas.");
        }

        sender.sendMessage(new TextComponentString("Groupe LifeLink supprime : " + groupName));
    }

    private void listGroups(ICommandSender sender, LifeLinkData data, @Nullable String groupName) throws CommandException {
        if (groupName != null) {
            Set<LifeLinkData.LinkedPlayer> players = data.getPlayers(groupName);
            if (players == null) {
                throw new CommandException("Le groupe '" + groupName + "' n'existe pas.");
            }

            sender.sendMessage(new TextComponentString(groupName + " : " + formatPlayers(players)));
            return;
        }

        Map<String, Set<LifeLinkData.LinkedPlayer>> groups = data.getGroups();
        if (groups.isEmpty()) {
            sender.sendMessage(new TextComponentString("Aucun groupe LifeLink."));
            return;
        }

        for (Map.Entry<String, Set<LifeLinkData.LinkedPlayer>> entry : groups.entrySet()) {
            sender.sendMessage(new TextComponentString(entry.getKey() + " : " + formatPlayers(entry.getValue())));
        }
    }

    private PlayerIdentity resolvePlayer(MinecraftServer server, String playerName) throws CommandException {
        EntityPlayerMP onlinePlayer = server.getPlayerList().getPlayerByUsername(playerName);
        if (onlinePlayer != null) {
            return new PlayerIdentity(onlinePlayer.getUniqueID(), onlinePlayer.getName());
        }

        GameProfile profile = server.getPlayerProfileCache().getGameProfileForUsername(playerName);
        if (profile == null || profile.getId() == null) {
            throw new CommandException("Joueur introuvable : " + playerName);
        }

        return new PlayerIdentity(profile.getId(), profile.getName());
    }

    private String formatPlayers(Set<LifeLinkData.LinkedPlayer> players) {
        if (players.isEmpty()) {
            return "(vide)";
        }

        List<String> names = new ArrayList<String>();
        for (LifeLinkData.LinkedPlayer player : players) {
            names.add(player.name);
        }

        Collections.sort(names);
        return joinNames(names);
    }

    private String joinNames(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(values.get(i));
        }
        return builder.toString();
    }

    private void requireArgs(String[] args, int min, String usage) throws WrongUsageException {
        if (args.length < min) {
            throw new WrongUsageException(usage);
        }
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "create", "add", "unlink", "delete", "list");
        }

        LifeLinkData data = LifeLinkData.get(server);
        if (args.length == 2 && ("add".equalsIgnoreCase(args[0]) || "delete".equalsIgnoreCase(args[0]) || "list".equalsIgnoreCase(args[0]))) {
            return getListOfStringsMatchingLastWord(args, data.getGroupNames());
        }

        if (("add".equalsIgnoreCase(args[0]) && args.length >= 3) || ("unlink".equalsIgnoreCase(args[0]) && args.length == 2)) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }

        return Collections.emptyList();
    }

    private static class PlayerIdentity {
        private final UUID uuid;
        private final String name;

        private PlayerIdentity(UUID uuid, String name) {
            this.uuid = uuid;
            this.name = name;
        }
    }
}
