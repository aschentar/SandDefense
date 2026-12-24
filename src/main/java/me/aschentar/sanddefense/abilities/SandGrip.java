package me.aschentar.sanddefense.abilities;

import com.projectkorra.projectkorra.GeneralMethods;
import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.attribute.Attribute;
import com.projectkorra.projectkorra.command.Commands;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.region.RegionProtection;
import com.projectkorra.projectkorra.util.DamageHandler;
import me.aschentar.sanddefense.SandConfig;
import me.aschentar.sanddefense.SandDefenseAddon;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public final class SandGrip extends SandAbility implements AddonAbility {

    private static final BlockData SAND_DATA = Material.SAND.createBlockData();
    private static final String DESCRIPTION = "A hand of sand grabs an enemy standing on sand and drags them towards you.";
    private static final String INSTRUCTIONS = "Look at an enemy standing on sand and left-click.";

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute(Attribute.RANGE)
    private double range;

    @Attribute(Attribute.DAMAGE)
    private double damage;

    private long holdTime;
    private double pullStrength;
    private double pullLift;
    private boolean hitPetsAndVillagers;

    private LivingEntity target;

    public SandGrip(Player player) {
        super(player);

        if (player == null || hasAbility(player, SandGrip.class)) {
            return;
        }

        if (!bPlayer.canBend(this) || !bPlayer.canSandbend()) {
            return;
        }

        setFields();

        Location eye = player.getEyeLocation();
        RayTraceResult result = player.getWorld().rayTrace(eye, eye.getDirection(), this.range,
                FluidCollisionMode.NEVER, true, 0.4,
                entity -> entity instanceof LivingEntity living && canAffect(living));
        if (result == null || !(result.getHitEntity() instanceof LivingEntity living) || !isOnSand(living)) {
            return;
        }

        this.target = living;
        living.getWorld().playSound(living.getLocation(), Sound.BLOCK_SAND_BREAK, 1.5f, 0.6f);
        if (this.damage > 0) {
            DamageHandler.damageEntity(living, this.damage, this);
        }
        start();
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.range = Math.max(1.0, config.getDouble("Range"));
        this.damage = config.getDouble("Damage");
        this.holdTime = config.getLong("HoldTime");
        this.pullStrength = config.getDouble("PullStrength");
        this.pullLift = config.getDouble("PullLift");
        this.hitPetsAndVillagers = config.getBoolean("HitPetsAndVillagers");
    }

    private boolean canAffect(LivingEntity living) {
        if (living.equals(player) || living.isDead() || living instanceof ArmorStand) {
            return false;
        }

        if (!this.hitPetsAndVillagers && (living instanceof AbstractVillager
                || living instanceof Tameable pet && pet.isTamed())) {
            return false;
        }

        if (living instanceof Player other) {
            GameMode mode = other.getGameMode();
            if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR
                    || Commands.invincible.contains(other.getName())) {
                return false;
            }
        }

        return !RegionProtection.isRegionProtected(player, living.getLocation(), this);
    }

    private boolean isOnSand(LivingEntity living) {
        Block below = living.getLocation().subtract(0, 0.1, 0).getBlock();
        return SandAbility.isSand(below) || SandAbility.isSand(below.getRelative(BlockFace.DOWN));
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !this.target.isValid()
                || !this.target.getWorld().equals(player.getWorld())
                || this.target.getLocation().distanceSquared(player.getLocation()) > (this.range + 4) * (this.range + 4)
                || !canAffect(this.target)) {
            remove();
            return;
        }

        World world = this.target.getWorld();
        world.spawnParticle(Particle.BLOCK, this.target.getLocation().add(0, 0.4, 0),
                8, 0.3, 0.3, 0.3, SAND_DATA);

        if (System.currentTimeMillis() - getStartTime() < this.holdTime) {
            PotionEffect current = this.target.getPotionEffect(PotionEffectType.SLOWNESS);
            if (current == null || current.getAmplifier() <= 3) {
                this.target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 5, 3, false, false, true));
            }
            return;
        }

        pull();
        remove();
    }

    private void pull() {
        if (!player.hasLineOfSight(this.target)) {
            return;
        }

        Vector toCaster = player.getLocation().toVector()
                .subtract(this.target.getLocation().toVector()).setY(0);
        double distance = toCaster.length();
        if (distance < 2.0) {
            return;
        }

        Vector velocity = toCaster.normalize()
                .multiply(Math.min(this.pullStrength, distance * 0.18))
                .setY(this.pullLift);
        GeneralMethods.setVelocity(this, this.target, velocity);
        this.target.getWorld().playSound(this.target.getLocation(), Sound.BLOCK_SAND_PLACE, 1.5f, 0.7f);
    }

    @Override
    public void remove() {
        if (isRemoved()) {
            return;
        }

        super.remove();
        bPlayer.addCooldown(this);
    }

    @Override
    public long getCooldown() {
        return this.cooldown;
    }

    @Override
    public Location getLocation() {
        return this.target != null ? this.target.getLocation() : (player != null ? player.getLocation() : null);
    }

    @Override
    public String getName() {
        return "SandGrip";
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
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
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.SandGrip.Description", DESCRIPTION);
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.SandGrip.Instructions", INSTRUCTIONS);
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 9000L);
        config.define("Range", 14.0);
        config.define("Damage", 1.0);
        config.define("HoldTime", 500L);
        config.define("PullStrength", 1.4);
        config.define("PullLift", 0.35);
        config.define("HitPetsAndVillagers", true);
        config.save();

        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.SandGrip.Description", DESCRIPTION);
        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.SandGrip.Instructions", INSTRUCTIONS);
        ConfigManager.languageConfig.save();
    }

    @Override
    public void stop() {}
}
