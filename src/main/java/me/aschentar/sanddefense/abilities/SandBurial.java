package me.aschentar.sanddefense.abilities;

import com.projectkorra.projectkorra.GeneralMethods;
import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.ComboAbility;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.ability.util.ComboManager.AbilityInformation;
import com.projectkorra.projectkorra.attribute.Attribute;
import com.projectkorra.projectkorra.command.Commands;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.region.RegionProtection;
import com.projectkorra.projectkorra.util.ClickType;
import com.projectkorra.projectkorra.util.DamageHandler;
import me.aschentar.sanddefense.SandConfig;
import me.aschentar.sanddefense.SandDefenseAddon;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class SandBurial extends SandAbility implements AddonAbility, ComboAbility {

    private static final String DESCRIPTION = "Collapse your dust wall and sand dome into a wave that throws enemies back and blinds them.";
    private static final String INSTRUCTIONS = "DustVeil (Left Click) > SandShield (Sneak) while both are active.";

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute(Attribute.RADIUS)
    private double radius;

    @Attribute(Attribute.DAMAGE)
    private double damage;

    @Attribute(Attribute.KNOCKBACK)
    private double knockback;

    @Attribute(Attribute.KNOCKUP)
    private double knockup;

    private double expandSpeed;
    private int blindnessTicks;
    private boolean hitPetsAndVillagers;

    private Location center;
    private double currentRadius = 1.0;
    private Particle.DustOptions dustOptions;
    private final Set<UUID> affected = new HashSet<>();

    public SandBurial(Player player) {
        super(player);

        if (player == null || hasAbility(player, SandBurial.class)) {
            return;
        }

        if (!bPlayer.canBendIgnoreBinds(this) || !bPlayer.canSandbend()) {
            return;
        }

        DustVeil veil = getAbility(player, DustVeil.class);
        SandShield shield = getAbility(player, SandShield.class);
        if (veil == null || shield == null) {
            return;
        }

        if (RegionProtection.isRegionProtected(player, player.getLocation(), this)) {
            return;
        }

        setFields();
        this.center = player.getLocation();

        veil.remove();
        shield.remove();

        World world = this.center.getWorld();
        world.playSound(this.center, Sound.BLOCK_SAND_BREAK, 2.0f, 0.5f);
        world.playSound(this.center, Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.6f);
        start();
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.radius = Math.max(1.0, config.getDouble("Radius"));
        this.expandSpeed = Math.max(0.1, config.getDouble("ExpandSpeed"));
        this.damage = config.getDouble("Damage");
        this.knockback = config.getDouble("Knockback");
        this.knockup = config.getDouble("Knockup");
        this.blindnessTicks = config.getInt("BlindnessTicks");
        this.hitPetsAndVillagers = config.getBoolean("HitPetsAndVillagers");
        this.dustOptions = new Particle.DustOptions(SandConfig.dustColor(), 2.0f);
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !player.getWorld().equals(this.center.getWorld())
                || !this.center.getWorld().isChunkLoaded(this.center.getBlockX() >> 4, this.center.getBlockZ() >> 4)) {
            remove();
            return;
        }

        this.currentRadius = Math.min(this.radius, this.currentRadius + this.expandSpeed);
        render();
        affectEntities();

        if (this.currentRadius >= this.radius) {
            remove();
        }
    }

    private void render() {
        World world = this.center.getWorld();
        int points = (int) Math.ceil(this.currentRadius * 8);
        for (int i = 0; i < points; i++) {
            double angle = 2 * Math.PI * i / points;
            world.spawnParticle(Particle.DUST, this.center.getX() + Math.cos(angle) * this.currentRadius,
                    this.center.getY() + 0.5, this.center.getZ() + Math.sin(angle) * this.currentRadius,
                    2, 0.1, 0.4, 0.1, 0.0, this.dustOptions);
        }
    }

    private void affectEntities() {
        for (Entity entity : this.center.getWorld().getNearbyEntities(this.center, this.currentRadius, 2.5, this.currentRadius)) {
            if (!(entity instanceof LivingEntity living) || !canAffect(living) || !this.affected.add(living.getUniqueId())) {
                continue;
            }

            Vector push = living.getLocation().toVector().subtract(this.center.toVector()).setY(0);
            if (push.lengthSquared() < 0.001) {
                push = player.getLocation().getDirection().setY(0);
            }
            if (push.lengthSquared() > 0.001) {
                push.normalize().multiply(this.knockback).setY(this.knockup);
                GeneralMethods.setVelocity(this, living, push);
            }

            if (this.damage > 0) {
                DamageHandler.damageEntity(living, this.damage, this);
            }
            if (this.blindnessTicks > 0) {
                living.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, this.blindnessTicks, 0, false, false, true));
            }
        }
    }

    private boolean canAffect(LivingEntity living) {
        if (living.equals(player) || living.isDead() || living instanceof ArmorStand) {
            return false;
        }

        if (!this.hitPetsAndVillagers && (living instanceof AbstractVillager
                || living instanceof Tameable pet && pet.isTamed())) {
            return false;
        }

        if (living instanceof Player target) {
            GameMode mode = target.getGameMode();
            if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR || Commands.invincible.contains(target.getName())) {
                return false;
            }
        }

        Location location = living.getLocation();
        double dx = location.getX() - this.center.getX();
        double dz = location.getZ() - this.center.getZ();
        return dx * dx + dz * dz <= this.currentRadius * this.currentRadius
                && !isBehindWall(living)
                && !RegionProtection.isRegionProtected(player, location, this);
    }

    private boolean isBehindWall(LivingEntity living) {
        Location from = this.center.clone().add(0, 1.0, 0);
        Vector path = living.getEyeLocation().toVector().subtract(from.toVector());
        double distance = path.length();
        return distance > 0.001 && from.getWorld().rayTraceBlocks(from, path.normalize(), distance,
                FluidCollisionMode.NEVER, true) != null;
    }

    @Override
    public void remove() {
        if (isRemoved()) {
            return;
        }

        super.remove();
        this.affected.clear();
        bPlayer.addCooldown(this);
    }

    @Override
    public Object createNewComboInstance(Player player) {
        return new SandBurial(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        return new ArrayList<>(List.of(
                new AbilityInformation("DustVeil", ClickType.LEFT_CLICK),
                new AbilityInformation("SandShield", ClickType.SHIFT_DOWN)
        ));
    }

    @Override
    public long getCooldown() {
        return this.cooldown;
    }

    @Override
    public Location getLocation() {
        return this.center != null ? this.center : (player != null ? player.getLocation() : null);
    }

    @Override
    public String getName() {
        return "SandBurial";
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return true;
    }

    @Override
    public String getAuthor() {
        return "Aschentar";
    }

    @Override
    public String getVersion() {
        return SandDefenseAddon.getAddonVersion();
    }

    @Override
    public String getDescription() {
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.SandBurial.Description", DESCRIPTION);
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.SandBurial.Instructions", INSTRUCTIONS);
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 15000L);
        config.define("Radius", 6.0);
        config.define("ExpandSpeed", 0.6);
        config.define("Damage", 2.0);
        config.define("Knockback", 1.2);
        config.define("Knockup", 0.4);
        config.define("BlindnessTicks", 40);
        config.define("HitPetsAndVillagers", true);
        config.save();

        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.SandBurial.Description", DESCRIPTION);
        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.SandBurial.Instructions", INSTRUCTIONS);
        ConfigManager.languageConfig.save();
    }

    @Override
    public void stop() {}
}
