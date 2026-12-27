package me.aschentar.sanddefense;

import com.projectkorra.projectkorra.BendingPlayer;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.event.PlayerSwingEvent;
import me.aschentar.sanddefense.abilities.DuneDrift;
import me.aschentar.sanddefense.abilities.DustVeil;
import me.aschentar.sanddefense.abilities.Quicksand;
import me.aschentar.sanddefense.abilities.SandArmor;
import me.aschentar.sanddefense.abilities.SandGrip;
import me.aschentar.sanddefense.abilities.SandShield;
import me.aschentar.sanddefense.abilities.SandSpike;
import me.aschentar.sanddefense.abilities.SandStep;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;

public final class SandDefenseListener implements Listener {

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) {
            return;
        }

        Player player = event.getPlayer();
        BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
        if (bPlayer == null) {
            return;
        }

        String boundAbility = bPlayer.getBoundAbilityName();
        if (boundAbility == null || bPlayer.isOnCooldown(boundAbility)) {
            return;
        }

        if ("SandArmor".equalsIgnoreCase(boundAbility)) {
            if (!bPlayer.canSandbend()) {
                return;
            }
            Block groundBlock = player.getLocation().getBlock().getRelative(BlockFace.DOWN);
            if (SandAbility.isSand(groundBlock)) {
                new SandArmor(player);
            }
        } else if ("SandShield".equalsIgnoreCase(boundAbility)) {
            new SandShield(player, false);
        } else if ("DuneDrift".equalsIgnoreCase(boundAbility)) {
            new DuneDrift(player, false);
        } else if ("SandStep".equalsIgnoreCase(boundAbility)) {
            new SandStep(player);
        } else if ("SandSpike".equalsIgnoreCase(boundAbility)) {
            new SandSpike(player);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlayerSwing(PlayerSwingEvent event) {
        Player player = event.getPlayer();
        BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
        if (bPlayer == null) {
            return;
        }

        String boundAbility = bPlayer.getBoundAbilityName();
        if (boundAbility == null || bPlayer.isOnCooldown(boundAbility)) {
            return;
        }

        if ("SandShield".equalsIgnoreCase(boundAbility)) {
            new SandShield(player, true);
        } else if ("DuneDrift".equalsIgnoreCase(boundAbility)) {
            new DuneDrift(player, true);
        } else if ("DustVeil".equalsIgnoreCase(boundAbility)) {
            new DustVeil(player);
        } else if ("Quicksand".equalsIgnoreCase(boundAbility)) {
            new Quicksand(player);
        } else if ("SandGrip".equalsIgnoreCase(boundAbility)) {
            new SandGrip(player);
        } else if ("SandSpike".equalsIgnoreCase(boundAbility)) {
            SandSpike.launch(player);
        }
    }
}