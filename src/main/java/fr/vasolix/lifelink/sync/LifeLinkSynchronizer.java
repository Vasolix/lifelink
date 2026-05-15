package fr.vasolix.lifelink.sync;

import fr.vasolix.lifelink.reset.LifeLinkGameResetManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.FoodStats;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class LifeLinkSynchronizer {
    private static final DamageSource LIFE_LINK_DAMAGE = new LifeLinkDamageSource().setDamageBypassesArmor();

    private final Map<UUID, PlayerState> lastStates = new HashMap<UUID, PlayerState>();
    private boolean applyingSync;

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || applyingSync || LifeLinkGameResetManager.INSTANCE.isResetInProgress()) {
            return;
        }

        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || server.getPlayerList() == null) {
            return;
        }

        syncPlayers(server.getPlayerList().getPlayers());
    }

    private void syncPlayers(List<EntityPlayerMP> players) {
        updateMaxHealth(players);

        SyncTarget healthTarget = null;
        SyncTarget foodTarget = null;
        int onlineCount = 0;
        for (EntityPlayerMP player : players) {
            if (player == null || player.isDead) {
                continue;
            }

            onlineCount++;
            PlayerState current = PlayerState.from(player);
            PlayerState previous = lastStates.get(player.getUniqueID());
            float healthScore = previous == null ? 0.0F : previous.healthDistanceTo(current);
            float foodScore = previous == null ? 0.0F : previous.foodDistanceTo(current);

            if (healthScore > 0.0F && (healthTarget == null || healthScore > healthTarget.score)) {
                healthTarget = new SyncTarget(player, current, healthScore);
            }

            if (foodScore > 0.0F && (foodTarget == null || foodScore > foodTarget.score)) {
                foodTarget = new SyncTarget(player, current, foodScore);
            }
        }

        if ((healthTarget == null && foodTarget == null) || onlineCount < 2) {
            rememberPlayerState(players);
            return;
        }

        applyingSync = true;
        try {
            for (EntityPlayerMP player : players) {
                if (player == null || player.isDead) {
                    continue;
                }

                if (healthTarget != null && player != healthTarget.player) {
                    applyHealth(player, healthTarget.state.health);
                }

                if (foodTarget != null && player != foodTarget.player) {
                    applyFood(player, foodTarget.state);
                }
            }
        } finally {
            applyingSync = false;
        }

        rememberPlayerState(players);
    }

    private void updateMaxHealth(List<EntityPlayerMP> players) {
        float maxHealth = Math.max(1, players.size()) * 10.0F;
        for (EntityPlayerMP player : players) {
            if (player == null) {
                continue;
            }

            player.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(maxHealth);
            if (!player.isDead && player.getHealth() > maxHealth) {
                player.setHealth(maxHealth);
            }
        }
    }

    private void applyHealth(EntityPlayerMP player, float health) {
        if (health <= 0.0F) {
            player.attackEntityFrom(LIFE_LINK_DAMAGE, Float.MAX_VALUE);
            return;
        }

        float targetHealth = Math.min(health, player.getMaxHealth());
        if (targetHealth < player.getHealth()) {
            player.attackEntityFrom(LIFE_LINK_DAMAGE, player.getHealth() - targetHealth);
            return;
        }

        if (targetHealth > player.getHealth()) {
            player.setHealth(targetHealth);
        }
    }

    private void applyFood(EntityPlayerMP player, PlayerState state) {
        player.getFoodStats().setFoodLevel(state.foodLevel);
        setFoodSaturation(player.getFoodStats(), state.saturationLevel);
    }

    private void setFoodSaturation(FoodStats foodStats, float saturationLevel) {
        ObfuscationReflectionHelper.setPrivateValue(
                FoodStats.class,
                foodStats,
                saturationLevel,
                "foodSaturationLevel",
                "field_75125_b"
        );
    }

    private void rememberPlayerState(List<EntityPlayerMP> players) {
        for (EntityPlayerMP player : players) {
            if (player != null && !player.isDead) {
                lastStates.put(player.getUniqueID(), PlayerState.from(player));
            }
        }
    }

    private static class SyncTarget {
        private final EntityPlayerMP player;
        private final PlayerState state;
        private final float score;

        private SyncTarget(EntityPlayerMP player, PlayerState state, float score) {
            this.player = player;
            this.state = state;
            this.score = score;
        }
    }

    private static class PlayerState {
        private final float health;
        private final int foodLevel;
        private final float saturationLevel;

        private PlayerState(float health, int foodLevel, float saturationLevel) {
            this.health = health;
            this.foodLevel = foodLevel;
            this.saturationLevel = saturationLevel;
        }

        private static PlayerState from(EntityPlayerMP player) {
            return new PlayerState(
                    player.getHealth(),
                    player.getFoodStats().getFoodLevel(),
                    player.getFoodStats().getSaturationLevel()
            );
        }

        private float healthDistanceTo(PlayerState other) {
            return Math.abs(health - other.health);
        }

        private float foodDistanceTo(PlayerState other) {
            return Math.abs(foodLevel - other.foodLevel)
                    + Math.abs(saturationLevel - other.saturationLevel);
        }
    }

    private static class LifeLinkDamageSource extends DamageSource {
        private LifeLinkDamageSource() {
            super("lifelink");
        }

        @Override
        public ITextComponent getDeathMessage(EntityLivingBase entityLivingBaseIn) {
            return new TextComponentString(entityLivingBaseIn.getName() + " meurt de la liaison entre joueur");
        }
    }
}
