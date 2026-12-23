package me.aschentar.sanddefense.abilities;

import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.attribute.Attribute;
import com.projectkorra.projectkorra.command.Commands;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.region.RegionProtection;
import me.aschentar.sanddefense.SandConfig;
import me.aschentar.sanddefense.SandDefenseAddon;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class DustVeil extends SandAbility implements AddonAbility {

    private static final BlockData SAND_DATA = Material.SAND.createBlockData();

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute(Attribute.DURATION)
    private long duration;

    private double durability;
    private double projectileDrain;
    private double wallWidth;
    private double wallHeight;
    private double wallCurve;
    private double columnSpacing;
    private double rowSpacing;
    private double centerDistance;
    private double hitboxRadius;
    private int collisionIntervalTicks;
    private int particleIntervalTicks;
    private float particleSize;
    private double projectileSlowFactor;
    private double projectileFallSpeed;
    private Particle.DustOptions dustOptions;

    private PotionEffect blindnessEffect;
    private PotionEffect slownessEffect;

    private int ticksElapsed = 0;
    private Location centerLocation;
    private Location reusableLocation;
    private Vector[] offsets;
    private double[] columnX;
    private double[] columnZ;
    private double minY;
    private double maxY;
    private BoundingBox broadPhase;
    private final Set<UUID> interceptedProjectiles = new HashSet<>();

    public DustVeil(Player player) {
        super(player);

        if (player == null) {
            return;
        }

        if (hasAbility(player, DustVeil.class)) {
            return;
        }

        if (!bPlayer.canBend(this) || !bPlayer.canSandbend()) {
            return;
        }

        setFields();

        Vector direction = player.getEyeLocation().getDirection().setY(0);
        if (direction.lengthSquared() < 0.001) {
            direction = player.getLocation().getDirection().setY(0);
        }
        if (direction.lengthSquared() < 0.001) {
            return;
        }
        direction.normalize();

        Location calculatedCenter = player.getLocation().add(direction.clone().multiply(this.centerDistance));
        if (calculatedCenter.getBlock().getType().isSolid()) {
            calculatedCenter = player.getLocation().add(direction.clone().multiply(this.centerDistance * 0.5));
        }

        if (RegionProtection.isRegionProtected(player, calculatedCenter, this)) {
            return;
        }

        this.centerLocation = calculatedCenter;
        this.reusableLocation = calculatedCenter.clone();

        buildWall(direction);
        start();
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.duration = config.getLong("Duration");
        this.durability = config.getDouble("Durability");
        this.projectileDrain = config.getDouble("ProjectileDrain");
        this.wallWidth = Math.max(0.5, config.getDouble("WallWidth"));
        this.wallHeight = Math.max(0.5, config.getDouble("WallHeight"));
        this.wallCurve = config.getDouble("WallCurve");
        this.columnSpacing = Math.max(0.2, config.getDouble("ColumnSpacing"));
        this.rowSpacing = Math.max(0.2, config.getDouble("RowSpacing"));
        this.centerDistance = Math.max(0.5, config.getDouble("CenterDistance"));
        this.hitboxRadius = Math.max(0.1, config.getDouble("HitboxRadius"));
        this.collisionIntervalTicks = Math.max(1, config.getInt("CollisionIntervalTicks"));
        this.particleIntervalTicks = Math.max(1, config.getInt("ParticleIntervalTicks"));
        this.particleSize = (float) config.getDouble("ParticleSize");
        this.projectileSlowFactor = config.getDouble("ProjectileSlowFactor");
        this.projectileFallSpeed = config.getDouble("ProjectileFallSpeed");
        this.dustOptions = new Particle.DustOptions(SandConfig.dustColor(), this.particleSize);

        this.blindnessEffect = createEffect(PotionEffectType.BLINDNESS, config.getInt("BlindnessTicks"), config.getInt("BlindnessAmplifier"));
        this.slownessEffect = createEffect(PotionEffectType.SLOWNESS, config.getInt("SlownessTicks"), config.getInt("SlownessAmplifier"));
    }

    private PotionEffect createEffect(PotionEffectType type, int ticks, int amplifier) {
        if (ticks <= 0 || amplifier < 0) {
            return null;
        }
        return new PotionEffect(type, ticks, amplifier, false, false, true);
    }

    private void buildWall(Vector direction) {
        Vector tangent = new Vector(-direction.getZ(), 0, direction.getX()).normalize();
        double halfWidth = this.wallWidth / 2.0;
        int columns = (int) Math.floor(this.wallWidth / this.columnSpacing) + 1;
        int rows = (int) Math.floor(this.wallHeight / this.rowSpacing) + 1;

        List<Vector> pointList = new ArrayList<>();
        this.columnX = new double[columns];
        this.columnZ = new double[columns];

        double bx1 = Double.MAX_VALUE;
        double bz1 = Double.MAX_VALUE;
        double bx2 = -Double.MAX_VALUE;
        double bz2 = -Double.MAX_VALUE;

        for (int c = 0; c < columns; c++) {
            double h = -halfWidth + c * this.columnSpacing;
            double curveOffset = -(h * h) * this.wallCurve;
            Vector horizontal = tangent.clone().multiply(h).add(direction.clone().multiply(curveOffset));

            double cx = this.centerLocation.getX() + horizontal.getX();
            double cz = this.centerLocation.getZ() + horizontal.getZ();
            this.columnX[c] = cx;
            this.columnZ[c] = cz;

            bx1 = Math.min(bx1, cx);
            bx2 = Math.max(bx2, cx);
            bz1 = Math.min(bz1, cz);
            bz2 = Math.max(bz2, cz);

            for (int r = 0; r < rows; r++) {
                pointList.add(horizontal.clone().add(new Vector(0, r * this.rowSpacing, 0)));
            }
        }

        this.offsets = pointList.toArray(new Vector[0]);
        this.minY = this.centerLocation.getY();
        this.maxY = this.centerLocation.getY() + this.wallHeight;
        this.broadPhase = new BoundingBox(
                bx1 - this.hitboxRadius, this.minY - 1.0, bz1 - this.hitboxRadius,
                bx2 + this.hitboxRadius, this.maxY + 1.0, bz2 + this.hitboxRadius
        );
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead()) {
            remove();
            return;
        }

        if (this.centerLocation == null || this.offsets == null || this.broadPhase == null) {
            remove();
            return;
        }

        World world = this.centerLocation.getWorld();
        if (world == null || !world.isChunkLoaded(this.centerLocation.getBlockX() >> 4, this.centerLocation.getBlockZ() >> 4)) {
            remove();
            return;
        }

        this.durability -= 1.0;
        this.ticksElapsed++;

        if (this.durability <= 0 || System.currentTimeMillis() - getStartTime() >= this.duration) {
            remove();
            return;
        }

        if (this.ticksElapsed % this.particleIntervalTicks == 0) {
            renderWall(world);
        }

        if (this.ticksElapsed % this.collisionIntervalTicks == 0) {
            affectEntities(world);
        }
    }

    private void renderWall(World world) {
        for (Vector offset : this.offsets) {
            this.reusableLocation.set(
                    this.centerLocation.getX() + offset.getX(),
                    this.centerLocation.getY() + offset.getY(),
                    this.centerLocation.getZ() + offset.getZ()
            );
            world.spawnParticle(Particle.DUST, this.reusableLocation, 1, 0.05, 0.05, 0.05, 0.0, this.dustOptions);
        }

        if (this.ticksElapsed % (this.particleIntervalTicks * 3) == 0) {
            world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, this.centerLocation.getX(), this.centerLocation.getY() + this.wallHeight / 2.0, this.centerLocation.getZ(), 2, this.wallWidth / 6.0, this.wallHeight / 6.0, this.wallWidth / 6.0, 0.005);
        }
    }

    private void affectEntities(World world) {
        for (Entity entity : world.getNearbyEntities(this.broadPhase)) {
            if (entity.getUniqueId().equals(player.getUniqueId()) || !isInsideWall(entity.getLocation())) {
                continue;
            }

            if (entity instanceof Projectile projectile) {
                if (projectile.getShooter() instanceof Entity shooter && shooter.getUniqueId().equals(player.getUniqueId())) {
                    continue;
                }

                if (this.interceptedProjectiles.add(projectile.getUniqueId())) {
                    Vector slowed = projectile.getVelocity().multiply(this.projectileSlowFactor).setY(this.projectileFallSpeed);
                    projectile.setVelocity(slowed);
                    world.spawnParticle(Particle.FALLING_DUST, projectile.getLocation(), 6, 0.1, 0.1, 0.1, 0.03, SAND_DATA);
                    world.playSound(projectile.getLocation(), Sound.BLOCK_SAND_HIT, 1.0f, 1.2f);
                    this.durability -= this.projectileDrain;
                }
            } else if (entity instanceof LivingEntity living && canAffect(living)) {
                if (this.blindnessEffect != null) {
                    living.addPotionEffect(this.blindnessEffect);
                }
                if (this.slownessEffect != null) {
                    living.addPotionEffect(this.slownessEffect);
                }
            }
        }
    }

    private boolean canAffect(LivingEntity living) {
        if (living.isDead() || living instanceof org.bukkit.entity.ArmorStand) {
            return false;
        }

        if (living instanceof Player target) {
            GameMode mode = target.getGameMode();
            if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR || Commands.invincible.contains(target.getName())) {
                return false;
            }
        }

        return !RegionProtection.isRegionProtected(player, living.getLocation(), this);
    }

    private boolean isInsideWall(Location location) {
        if (location.getY() < this.minY - 1.0 || location.getY() > this.maxY + 0.5) {
            return false;
        }

        double radiusSquared = this.hitboxRadius * this.hitboxRadius;
        for (int i = 0; i < this.columnX.length; i++) {
            double dx = location.getX() - this.columnX[i];
            double dz = location.getZ() - this.columnZ[i];
            if (dx * dx + dz * dz <= radiusSquared) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void remove() {
        if (isRemoved()) {
            return;
        }

        super.remove();
        this.interceptedProjectiles.clear();

        if (bPlayer != null) {
            bPlayer.addCooldown(this);
        }
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return centerLocation != null ? centerLocation : (player != null ? player.getLocation() : null);
    }

    @Override
    public String getName() {
        return "DustVeil";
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
        return ConfigManager.languageConfig.get().getString(
                "ExtraAbilities." + getName() + ".Description",
                "Raise an expansive curved wall of dense dust that intercepts projectiles and blinds enemies pushing through it."
        );
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString(
                "ExtraAbilities." + getName() + ".Instructions",
                "Left-click with DustVeil bound to erect a protective dust wall in front of you."
        );
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 8000L);
        config.define("Duration", 7000L);
        config.define("Durability", 140.0);
        config.define("ProjectileDrain", 15.0);
        config.define("WallWidth", 8.0);
        config.define("WallHeight", 3.5);
        config.define("WallCurve", 0.06);
        config.define("ColumnSpacing", 0.8);
        config.define("RowSpacing", 0.7);
        config.define("CenterDistance", 3.0);
        config.define("HitboxRadius", 0.8);
        config.define("CollisionIntervalTicks", 2);
        config.define("ParticleIntervalTicks", 1);
        config.define("ParticleSize", 2.0);
        config.define("ProjectileSlowFactor", 0.05);
        config.define("ProjectileFallSpeed", -0.15);
        config.define("BlindnessTicks", 30);
        config.define("BlindnessAmplifier", 0);
        config.define("SlownessTicks", 30);
        config.define("SlownessAmplifier", 1);
        config.save();

        String langPath = "ExtraAbilities." + getName() + ".";
        ConfigManager.languageConfig.get().addDefault(langPath + "Description", "Raise an expansive curved wall of dense dust that intercepts projectiles and blinds enemies pushing through it.");
        ConfigManager.languageConfig.get().addDefault(langPath + "Instructions", "Left-click with DustVeil bound to erect a protective dust wall in front of you.");
        ConfigManager.languageConfig.save();
    }

    @Override
    public void stop() {}
}
