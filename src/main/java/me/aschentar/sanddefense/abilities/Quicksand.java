package me.aschentar.sanddefense.abilities;

import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.attribute.Attribute;
import com.projectkorra.projectkorra.command.Commands;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.region.RegionProtection;
import me.aschentar.sanddefense.SandConfig;
import me.aschentar.sanddefense.SandDefenseAddon;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Set;

public final class Quicksand extends SandAbility implements AddonAbility {

    private static final BlockData SAND_DATA = Material.SAND.createBlockData();
    private static final int EFFECT_TICKS = 10;

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute(Attribute.DURATION)
    private long duration;

    @Attribute(Attribute.RADIUS)
    private double radius;

    @Attribute(Attribute.RANGE)
    private double range;

    private long warmup;
    private double jumpMultiplier;
    private int slownessAmplifier;

    private Location center;
    private NamespacedKey jumpKey;
    private final Set<LivingEntity> held = new HashSet<>();
    private int ticks;

    public Quicksand(Player player) {
        super(player);

        if (player == null || hasAbility(player, Quicksand.class)) {
            return;
        }

        if (!bPlayer.canBend(this) || !bPlayer.canSandbend()) {
            return;
        }

        setFields();

        Block target = player.getTargetBlockExact((int) this.range);
        if (target == null || !SandAbility.isSand(target) || !target.getRelative(BlockFace.UP).isPassable()) {
            return;
        }

        Location location = target.getLocation().add(0.5, 1.0, 0.5);
        if (RegionProtection.isRegionProtected(player, location, this)) {
            return;
        }

        this.center = location;
        this.jumpKey = new NamespacedKey(SandDefenseAddon.getInstance(), "quicksand_jump");
        location.getWorld().playSound(location, Sound.BLOCK_SAND_BREAK, 1.5f, 0.5f);
        start();
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.duration = config.getLong("Duration");
        this.warmup = config.getLong("Warmup");
        this.radius = Math.max(1.0, config.getDouble("Radius"));
        this.range = Math.max(1.0, config.getDouble("Range"));
        this.jumpMultiplier = Math.max(0.0, Math.min(1.0, config.getDouble("JumpMultiplier")));
        this.slownessAmplifier = config.getInt("SlownessAmplifier");
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !player.getWorld().equals(this.center.getWorld())
                || !this.center.getWorld().isChunkLoaded(this.center.getBlockX() >> 4, this.center.getBlockZ() >> 4)) {
            remove();
            return;
        }

        long elapsed = System.currentTimeMillis() - getStartTime();
        if (elapsed >= this.warmup + this.duration) {
            remove();
            return;
        }

        this.ticks++;
        boolean active = elapsed >= this.warmup;

        if (this.ticks % 4 == 0) {
            render(active);
        }
        if (active && this.ticks % 2 == 0) {
            affectEntities();
        }
    }

    private void render(boolean active) {
        World world = this.center.getWorld();
        int points = (int) Math.ceil(this.radius * 6);
        for (int i = 0; i < points; i++) {
            double angle = 2 * Math.PI * i / points;
            world.spawnParticle(Particle.BLOCK, this.center.getX() + Math.cos(angle) * this.radius,
                    this.center.getY() + 0.1, this.center.getZ() + Math.sin(angle) * this.radius,
                    1, 0.05, 0.0, 0.05, SAND_DATA);
        }
        if (active) {
            world.spawnParticle(Particle.FALLING_DUST, this.center.getX(), this.center.getY() + 0.3,
                    this.center.getZ(), 15, this.radius / 2, 0.1, this.radius / 2, SAND_DATA);
        }
    }

    private void affectEntities() {
        Set<LivingEntity> inside = new HashSet<>();

        for (Entity entity : this.center.getWorld().getNearbyEntities(this.center, this.radius, 2.0, this.radius)) {
            if (entity instanceof LivingEntity living && canAffect(living)) {
                inside.add(living);
                slow(living);
            }
        }

        for (LivingEntity living : this.held) {
            if (!inside.contains(living)) {
                restoreJump(living);
            }
        }
        this.held.clear();
        this.held.addAll(inside);
    }

    private boolean canAffect(LivingEntity living) {
        if (living.equals(player) || living.isDead() || living instanceof ArmorStand || living.isGliding()) {
            return false;
        }

        if (living instanceof Player target) {
            GameMode mode = target.getGameMode();
            if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR || target.isFlying()
                    || Commands.invincible.contains(target.getName())) {
                return false;
            }
        }

        Location location = living.getLocation();
        double dx = location.getX() - this.center.getX();
        double dz = location.getZ() - this.center.getZ();
        if (dx * dx + dz * dz > this.radius * this.radius) {
            return false;
        }

        Block below = location.clone().subtract(0, 0.1, 0).getBlock();
        if (!SandAbility.isSand(below) && !SandAbility.isSand(below.getRelative(BlockFace.DOWN))) {
            return false;
        }

        return !isBehindWall(living) && !RegionProtection.isRegionProtected(player, location, this);
    }

    private boolean isBehindWall(LivingEntity living) {
        Location from = this.center.clone().add(0, 0.5, 0);
        Vector path = living.getEyeLocation().toVector().subtract(from.toVector());
        double distance = path.length();
        return distance > 0.001 && from.getWorld().rayTraceBlocks(from, path.normalize(), distance,
                FluidCollisionMode.NEVER, true) != null;
    }

    private void slow(LivingEntity living) {
        PotionEffect current = living.getPotionEffect(PotionEffectType.SLOWNESS);
        if (this.slownessAmplifier >= 0 && (current == null || current.getAmplifier() <= this.slownessAmplifier)) {
            living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, EFFECT_TICKS,
                    this.slownessAmplifier, false, false, true));
        }

        AttributeInstance jump = living.getAttribute(org.bukkit.attribute.Attribute.JUMP_STRENGTH);
        if (jump != null && jump.getModifier(this.jumpKey) == null) {
            jump.addTransientModifier(new AttributeModifier(this.jumpKey, this.jumpMultiplier - 1.0,
                    AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    private void restoreJump(LivingEntity living) {
        AttributeInstance jump = living.getAttribute(org.bukkit.attribute.Attribute.JUMP_STRENGTH);
        if (jump != null) {
            jump.removeModifier(this.jumpKey);
        }
    }

    @Override
    public void remove() {
        if (isRemoved()) {
            return;
        }

        super.remove();
        this.held.forEach(this::restoreJump);
        this.held.clear();
        bPlayer.addCooldown(this);
    }

    @Override
    public long getCooldown() {
        return this.cooldown;
    }

    @Override
    public Location getLocation() {
        return this.center != null ? this.center : player.getLocation();
    }

    @Override
    public String getName() {
        return "Quicksand";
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
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.Quicksand.Description",
                "Loosen the sand so that enemies sink into it and struggle to move and jump.");
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.Quicksand.Instructions",
                "Look at sand and left-click.");
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 10000L);
        config.define("Duration", 5000L);
        config.define("Warmup", 500L);
        config.define("Radius", 5.0);
        config.define("Range", 12.0);
        config.define("JumpMultiplier", 0.5);
        config.define("SlownessAmplifier", 1);
        config.save();

        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.Quicksand.Description",
                "Loosen the sand so that enemies sink into it and struggle to move and jump.");
        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.Quicksand.Instructions",
                "Look at sand and left-click.");
        ConfigManager.languageConfig.save();
    }

    @Override
    public void stop() {}
}
