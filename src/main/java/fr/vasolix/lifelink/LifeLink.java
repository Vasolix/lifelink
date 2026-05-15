package fr.vasolix.lifelink;

import fr.vasolix.lifelink.command.CommandLifeLink;
import fr.vasolix.lifelink.sync.LifeLinkSynchronizer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;

@Mod(modid = LifeLink.MOD_ID, name = LifeLink.NAME, version = LifeLink.VERSION, acceptableRemoteVersions = "*")
public class LifeLink {
    public static final String MOD_ID = "lifelink";
    public static final String NAME = "LifeLink";
    public static final String VERSION = "1.0.0";

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(new LifeLinkSynchronizer());
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandLifeLink());
    }
}
