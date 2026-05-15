package fr.vasolix.lifelink.reset;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.GameType;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.File;

public class LifeLinkGameResetManager {
    public static final LifeLinkGameResetManager INSTANCE = new LifeLinkGameResetManager();

    private static final int RESET_DELAY_SECONDS = 10;
    private static final int RESET_DELAY_TICKS = RESET_DELAY_SECONDS * 20;

    private boolean resetInProgress;
    private int ticksRemaining;
    private int lastAnnouncedSecond;
    private File worldDirectory;

    private LifeLinkGameResetManager() {
    }

    public boolean isResetInProgress() {
        return resetInProgress;
    }

    @SubscribeEvent
    public void onPlayerDeath(LivingDeathEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayerMP)) {
            return;
        }

        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null) {
            startReset(server);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !resetInProgress) {
            return;
        }

        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return;
        }

        keepPlayersSpectator(server);
        ticksRemaining--;
        announceCountdown(server);

        if (ticksRemaining <= 0) {
            shutdownServer(server);
        }
    }

    private void startReset(MinecraftServer server) {
        if (resetInProgress) {
            return;
        }

        resetInProgress = true;
        ticksRemaining = RESET_DELAY_TICKS;
        lastAnnouncedSecond = -1;
        worldDirectory = new File(server.getDataDirectory(), server.getFolderName());

        server.getPlayerList().sendMessage(new TextComponentString("Fin de partie."));
        announceCountdown(server);
        keepPlayersSpectator(server);
    }

    private void announceCountdown(MinecraftServer server) {
        int secondsRemaining = Math.max(1, (ticksRemaining + 19) / 20);
        if (secondsRemaining == lastAnnouncedSecond) {
            return;
        }

        lastAnnouncedSecond = secondsRemaining;
        server.getPlayerList().sendMessage(new TextComponentString("Nouvelle map dans " + secondsRemaining + " seconde" + (secondsRemaining > 1 ? "s." : ".")));
    }

    private void keepPlayersSpectator(MinecraftServer server) {
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            if (!player.isDead) {
                player.setGameType(GameType.SPECTATOR);
            }
        }
    }

    private void shutdownServer(MinecraftServer server) {
        server.getPlayerList().sendMessage(new TextComponentString("Generation d'une nouvelle map. Reconnecte-toi dans quelques secondes."));

        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            player.connection.disconnect(new TextComponentString("Nouvelle map en generation, reconnecte-toi dans quelques secondes."));
        }

        server.getPlayerList().saveAllPlayerData();
        server.saveAllWorlds(false);
        server.initiateShutdown();
    }

    public void deleteWorldAfterShutdown() {
        if (!resetInProgress || worldDirectory == null) {
            return;
        }

        deleteRecursively(worldDirectory);
        resetInProgress = false;
        ticksRemaining = 0;
        lastAnnouncedSecond = -1;
        worldDirectory = null;
    }

    private void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }

        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }

        file.delete();
    }
}
