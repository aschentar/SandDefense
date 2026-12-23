package me.aschentar.sanddefense.abilities;

import com.projectkorra.projectkorra.GeneralMethods;
import com.projectkorra.projectkorra.ProjectKorra;
import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.CoreAbility;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.ability.util.Collision;
import com.projectkorra.projectkorra.ability.util.CollisionInitializer;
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
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SandShield extends SandAbility implements AddonAbility {

    public enum Mode {
        DOME,
        DISC
    }

    private static final BlockData SAND_DATA = Material.SAND.createBlockData();

    private static final double[] DOME_HEIGHT_STEPS = {0.1, 0.6, 1.2, 1.8, 2.3, 2.7};
    private static final int[] DOME_POINTS_PER_STEP = {16, 14, 12, 10, 8, 4};
    private static final int DISC_RINGS = 3;
    private static final int DISC_POINTS_PER_RING = 10;

    private static final double DOME_PROJECTILE_MARGIN = 0.35;
    private static final double DOME_SEARCH_MARGIN = 0.8;
    private static final double DOME_FLOOR_MARGIN = -0.2;
    private static final double DISC_PROJECTILE_THICKNESS = 0.8;
    private static final double DISC_ENTITY_THICKNESS = 1.0;

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute("DomeDuration")
    private long domeDuration;

    @Attribute("DiscDuration")
    private long discDuration;

    @Attribute("DomeRadius")
    private double domeRadius;

    @Attribute("DiscRadius")
    private double discRadius;

    @Attribute(Attribute.DAMAGE)
    private double damage;

    @Attribute(Attribute.KNOCKBACK)
    private double knockback;

    private long damageIntervalMillis;
    private double knockbackVertical;
    private double discKnockbackMultiplier;
    private double discKnockbackVertical;
    private double discDistance;
    private double earthSourceRange;
    private double rotationStep;
    private int particleInterval;

    private boolean deflectProjectiles;
    private double projectileMinSpeed;

    private boolean blockAbilities;
    private double durability;
    private double abilityDrain;

    private PotionEffect blindnessEffect;
    private PotionEffect slownessEffect;
    private PotionEffect casterSlowEffect;

    private Particle.DustOptions dustOptions;
    private Particle.DustOptions swirlOptions;

    private Mode currentMode;
    private int tickCounter = 0;
    private double rotationPhase = 0.0;

    private final Location reusableCenterLoc = new Location(null, 0, 0, 0);
    private final Location reusableParticleLoc = new Location(null, 0, 0, 0);
    private final Vector reusableVelocity = new Vector();
    private final Map<UUID, Long> lastDamageTimes = new HashMap<>();

    public SandShield(Player player) {
        this(player, false);
    }

    public SandShield(Player player, boolean isClick) {
        super(player);

        if (player == null) {
            return;
        }

        if (!bPlayer.canBend(this) || !bPlayer.canSandbend()) {
            return;
        }

        SandShield activeShield = getAbility(player, SandShield.class);
        if (activeShield != null) {
            if (isClick && activeShield.currentMode == Mode.DOME) {
                activeShield.remove();
            }
            return;
        }

        setFields();

        player.getLocation(this.reusableCenterLoc);
        if (!hasEarthSource(this.reusableCenterLoc)) {
            return;
        }

        if (RegionProtection.isRegionProtected(player, this.reusableCenterLoc, this)) {
            return;
        }

        this.currentMode = isClick ? Mode.DISC : Mode.DOME;
        this.reusableParticleLoc.setWorld(this.reusableCenterLoc.getWorld());

        World world = this.reusableCenterLoc.getWorld();
        if (world != null) {
            if (this.currentMode == Mode.DOME) {
                world.playSound(this.reusableCenterLoc, Sound.BLOCK_SAND_BREAK, 1.2f, 0.6f);
                world.playSound(this.reusableCenterLoc, Sound.ENTITY_BREEZE_WIND_BURST, 0.9f, 0.8f);
            } else {
                world.playSound(this.reusableCenterLoc, Sound.BLOCK_SAND_PLACE, 1.1f, 1.4f);
                world.playSound(this.reusableCenterLoc, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.2f);
            }
        }

        start();
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.domeDuration = config.getLong("DomeDuration");
        this.discDuration = config.getLong("DiscDuration");
        this.domeRadius = config.getDouble("DomeRadius");
        this.discRadius = config.getDouble("DiscRadius");
        this.discDistance = config.getDouble("DiscDistance");
        this.damage = config.getDouble("Damage");
        this.damageIntervalMillis = config.getLong("DamageIntervalMillis");
        this.knockback = config.getDouble("Knockback");
        this.knockbackVertical = config.getDouble("KnockbackVertical");
        this.discKnockbackMultiplier = config.getDouble("DiscKnockbackMultiplier");
        this.discKnockbackVertical = config.getDouble("DiscKnockbackVertical");
        this.earthSourceRange = config.getDouble("EarthSourceRange");
        this.rotationStep = Math.toRadians(config.getDouble("RotationSpeed"));
        this.particleInterval = Math.max(1, config.getInt("ParticleIntervalTicks"));

        this.deflectProjectiles = config.getBoolean("DeflectProjectiles");
        this.projectileMinSpeed = config.getDouble("ProjectileMinSpeed");

        this.blockAbilities = config.getBoolean("BlockAbilities");
        this.durability = config.getDouble("AbilityDurability");
        this.abilityDrain = config.getDouble("AbilityDrain");

        this.blindnessEffect = createEffect(PotionEffectType.BLINDNESS, config.getInt("BlindnessTicks"), config.getInt("BlindnessAmplifier"), true);
        this.slownessEffect = createEffect(PotionEffectType.SLOWNESS, config.getInt("SlownessTicks"), config.getInt("SlownessAmplifier"), true);
        this.casterSlowEffect = createEffect(PotionEffectType.SLOWNESS, config.getInt("CasterSlowTicks"), config.getInt("CasterSlowAmplifier"), false);

        this.dustOptions = new Particle.DustOptions(SandConfig.dustColor(), 1.6f);
        this.swirlOptions = new Particle.DustOptions(config.getColor("SwirlColor"), 1.0f);
    }

    private PotionEffect createEffect(PotionEffectType type, int ticks, int amplifier, boolean particles) {
        if (ticks <= 0 || amplifier < 0) {
            return null;
        }
        return new PotionEffect(type, ticks, amplifier, false, false, particles);
    }

    private boolean isEarthBlock(Block block) {
        return block != null && (isEarth(block) || isSand(block) || isMud(block));
    }

    private boolean hasEarthSource(Location center) {
        Block feet = center.getBlock();
        Block under = feet.getRelative(BlockFace.DOWN);
        if (isEarthBlock(feet) || isEarthBlock(under)) {
            return true;
        }

        World world = center.getWorld();
        if (world == null) {
            return false;
        }

        RayTraceResult hit = world.rayTraceBlocks(center, new Vector(0, -1, 0), this.earthSourceRange, FluidCollisionMode.NEVER, true);
        return hit != null && isEarthBlock(hit.getHitBlock());
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !bPlayer.canBend(this)) {
            remove();
            return;
        }

        long elapsed = System.currentTimeMillis() - getStartTime();

        if (this.currentMode == Mode.DOME) {
            if (!player.isSneaking() || elapsed > this.domeDuration) {
                remove();
                return;
            }
            if (this.casterSlowEffect != null) {
                player.addPotionEffect(this.casterSlowEffect);
            }
        } else {
            if (elapsed > this.discDuration) {
                remove();
                return;
            }
        }

        player.getLocation(this.reusableCenterLoc);
        World world = this.reusableCenterLoc.getWorld();
        if (world == null) {
            remove();
            return;
        }

        int chunkX = this.reusableCenterLoc.getBlockX() >> 4;
        int chunkZ = this.reusableCenterLoc.getBlockZ() >> 4;
        if (!world.isChunkLoaded(chunkX, chunkZ)) {
            remove();
            return;
        }

        if (RegionProtection.isRegionProtected(player, this.reusableCenterLoc, this)) {
            remove();
            return;
        }

        this.tickCounter++;
        this.rotationPhase = (this.rotationPhase + this.rotationStep) % (Math.PI * 2.0);

        if (this.currentMode == Mode.DOME) {
            progressDome();
        } else {
            progressDisc();
        }
    }

    private void progressDome() {
        World world = this.reusableCenterLoc.getWorld();
        double cx = this.reusableCenterLoc.getX();
        double cy = this.reusableCenterLoc.getY();
        double cz = this.reusableCenterLoc.getZ();

        if (this.tickCounter % this.particleInterval == 0) {
            renderDome(world, cx, cy, cz);
        }

        if (this.tickCounter % 14 == 0) {
            world.playSound(this.reusableCenterLoc, Sound.BLOCK_SAND_STEP, 0.65f, 1.15f);
        }

        interceptDomeProjectiles(cx, cy, cz);
        applyDomeCombat(cx, cy, cz);
    }

    private void renderDome(World world, double cx, double cy, double cz) {
        for (int i = 0; i < DOME_HEIGHT_STEPS.length; i++) {
            double h = DOME_HEIGHT_STEPS[i];
            if (h >= this.domeRadius) {
                continue;
            }

            double ringRadius = Math.sqrt(Math.max(0.0, (this.domeRadius * this.domeRadius) - (h * h)));
            int count = DOME_POINTS_PER_STEP[i];
            double angleStep = (Math.PI * 2.0) / count;
            double ringRotation = this.rotationPhase * ((i % 2 == 0) ? 1.0 : -1.0);

            for (int p = 0; p < count; p++) {
                double angle = ringRotation + (p * angleStep);
                double px = cx + ringRadius * Math.cos(angle);
                double pz = cz + ringRadius * Math.sin(angle);

                this.reusableParticleLoc.set(px, cy + h, pz);
                world.spawnParticle(Particle.DUST, this.reusableParticleLoc, 1, 0.02, 0.02, 0.02, 0.0, this.dustOptions);
            }
        }

        this.reusableParticleLoc.set(cx, cy + this.domeRadius, cz);
        world.spawnParticle(Particle.DUST, this.reusableParticleLoc, 2, 0.08, 0.02, 0.08, 0.0, this.dustOptions);

        double swirlAngle = -this.rotationPhase * 2.2;
        double swirlRadius = this.domeRadius * 0.95;
        this.reusableParticleLoc.set(
                cx + swirlRadius * Math.cos(swirlAngle),
                cy + 0.3,
                cz + swirlRadius * Math.sin(swirlAngle)
        );
        world.spawnParticle(Particle.DUST, this.reusableParticleLoc, 1, 0.03, 0.03, 0.03, 0.0, this.swirlOptions);
    }

    private void interceptDomeProjectiles(double cx, double cy, double cz) {
        World world = this.reusableCenterLoc.getWorld();
        double radiusSq = (this.domeRadius + DOME_PROJECTILE_MARGIN) * (this.domeRadius + DOME_PROJECTILE_MARGIN);
        double searchRadius = this.domeRadius + DOME_SEARCH_MARGIN;

        for (Entity entity : world.getNearbyEntities(this.reusableCenterLoc, searchRadius, searchRadius, searchRadius)) {
            if (!(entity instanceof Projectile projectile) || !isDeflectable(projectile)) {
                continue;
            }

            double dx = projectile.getX() - cx;
            double dy = projectile.getY() - cy;
            double dz = projectile.getZ() - cz;

            if (dy >= DOME_FLOOR_MARGIN && dy <= (this.domeRadius + 0.4) && (dx * dx + dy * dy + dz * dz) <= radiusSq) {
                Vector outward = new Vector(dx, dy, dz);
                deflectProjectile(projectile, outward, 1.2f);
            }
        }
    }

    private boolean isDeflectable(Projectile projectile) {
        if (projectile.getShooter() != null && projectile.getShooter().equals(player)) {
            return false;
        }
        return !(projectile instanceof AbstractArrow arrow && arrow.isInBlock());
    }

    private void deflectProjectile(Projectile projectile, Vector direction, float pitch) {
        Location location = projectile.getLocation();
        World world = projectile.getWorld();
        world.spawnParticle(Particle.FALLING_DUST, location, 6, 0.1, 0.1, 0.1, 0.04, SAND_DATA);
        world.playSound(location, Sound.BLOCK_SAND_HIT, 1.0f, pitch);

        if (!this.deflectProjectiles) {
            projectile.remove();
            return;
        }

        Vector velocity = projectile.getVelocity();
        if (direction.lengthSquared() < 1.0E-6) {
            direction = velocity.clone().multiply(-1);
        }
        if (direction.lengthSquared() < 1.0E-6) {
            projectile.remove();
            return;
        }

        double speed = Math.max(velocity.length(), this.projectileMinSpeed);
        projectile.setVelocity(direction.normalize().multiply(speed));
    }

    private boolean canAffect(LivingEntity target) {
        if (target.equals(player) || target instanceof ArmorStand || target.isDead() || !target.isValid()) {
            return false;
        }

        if (target instanceof Player targetPlayer) {
            GameMode gm = targetPlayer.getGameMode();
            if (gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR || Commands.invincible.contains(targetPlayer.getName())) {
                return false;
            }
        }

        return !RegionProtection.isRegionProtected(player, target.getLocation(), this);
    }

    private void damageIfReady(LivingEntity target, long now) {
        long lastHit = this.lastDamageTimes.getOrDefault(target.getUniqueId(), 0L);
        if (now - lastHit >= this.damageIntervalMillis) {
            DamageHandler.damageEntity(target, this.damage, this);
            this.lastDamageTimes.put(target.getUniqueId(), now);
        }
    }

    private void applyDomeCombat(double cx, double cy, double cz) {
        World world = this.reusableCenterLoc.getWorld();
        long now = System.currentTimeMillis();
        double radiusSq = this.domeRadius * this.domeRadius;

        for (Entity entity : world.getNearbyEntities(this.reusableCenterLoc, this.domeRadius + 0.6, this.domeRadius + 0.8, this.domeRadius + 0.6)) {
            if (!(entity instanceof LivingEntity target) || !canAffect(target)) {
                continue;
            }

            Location targetLoc = target.getLocation();
            double dx = targetLoc.getX() - cx;
            double dy = targetLoc.getY() - cy;
            double dz = targetLoc.getZ() - cz;
            double distSq = dx * dx + dy * dy + dz * dz;

            if (dy >= DOME_FLOOR_MARGIN && dy <= (this.domeRadius + 0.5) && distSq <= radiusSq) {
                double dist = Math.sqrt(distSq);
                if (dist > 0.001) {
                    this.reusableVelocity.setX((dx / dist) * this.knockback);
                    this.reusableVelocity.setY(this.knockbackVertical);
                    this.reusableVelocity.setZ((dz / dist) * this.knockback);
                    GeneralMethods.setVelocity(this, target, this.reusableVelocity);
                }

                if (this.blindnessEffect != null) {
                    target.addPotionEffect(this.blindnessEffect);
                }
                if (this.slownessEffect != null) {
                    target.addPotionEffect(this.slownessEffect);
                }

                damageIfReady(target, now);
            }
        }
    }

    private void progressDisc() {
        World world = this.reusableCenterLoc.getWorld();
        Location eyeLoc = player.getEyeLocation();

        Vector dir = eyeLoc.getDirection().normalize();

        Vector upBase = (Math.abs(dir.getY()) > 0.95) ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector right = dir.clone().crossProduct(upBase).normalize();
        Vector up = right.clone().crossProduct(dir).normalize();

        Location discCenter = eyeLoc.clone().add(dir.clone().multiply(this.discDistance));
        this.reusableCenterLoc.setX(discCenter.getX());
        this.reusableCenterLoc.setY(discCenter.getY());
        this.reusableCenterLoc.setZ(discCenter.getZ());

        if (this.tickCounter % this.particleInterval == 0) {
            renderDiscParticles(world, discCenter, right, up);
        }
        interceptDiscProjectiles(discCenter, dir);
        applyDiscCombat(discCenter, dir);
    }

    private void renderDiscParticles(World world, Location center, Vector right, Vector up) {
        double angleStep = (Math.PI * 2.0) / DISC_POINTS_PER_RING;

        for (int r = 1; r <= DISC_RINGS; r++) {
            double currentR = (this.discRadius / DISC_RINGS) * r;
            double rotationOffset = this.rotationPhase * (r % 2 == 0 ? 1.0 : -1.0);

            for (int p = 0; p < DISC_POINTS_PER_RING; p++) {
                double angle = rotationOffset + (p * angleStep);
                double cos = Math.cos(angle) * currentR;
                double sin = Math.sin(angle) * currentR;

                this.reusableParticleLoc.set(
                        center.getX() + right.getX() * cos + up.getX() * sin,
                        center.getY() + right.getY() * cos + up.getY() * sin,
                        center.getZ() + right.getZ() * cos + up.getZ() * sin
                );

                world.spawnParticle(Particle.DUST, this.reusableParticleLoc, 1, 0.02, 0.02, 0.02, 0.0, this.dustOptions);
            }
        }

        world.spawnParticle(Particle.DUST, center, 2, 0.12, 0.12, 0.12, 0.0, this.swirlOptions);
    }

    private void interceptDiscProjectiles(Location discCenter, Vector discNormal) {
        World world = discCenter.getWorld();
        if (world == null) {
            return;
        }

        double maxRadiusSq = this.discRadius * this.discRadius;
        double searchRadius = this.discRadius + 0.6;

        for (Entity entity : world.getNearbyEntities(discCenter, searchRadius, searchRadius, searchRadius)) {
            if (!(entity instanceof Projectile projectile) || !isDeflectable(projectile)) {
                continue;
            }

            Vector toProj = projectile.getLocation().toVector().subtract(discCenter.toVector());
            double distAlongNormal = toProj.dot(discNormal);

            if (Math.abs(distAlongNormal) <= DISC_PROJECTILE_THICKNESS) {
                double planarDistSq = toProj.lengthSquared() - (distAlongNormal * distAlongNormal);
                if (planarDistSq <= maxRadiusSq) {
                    double approach = projectile.getVelocity().dot(discNormal);
                    Vector push = discNormal.clone().multiply(approach <= 0 ? 1.0 : -1.0);
                    deflectProjectile(projectile, push, 1.3f);
                }
            }
        }
    }

    private void applyDiscCombat(Location discCenter, Vector discNormal) {
        World world = discCenter.getWorld();
        if (world == null) {
            return;
        }

        long now = System.currentTimeMillis();
        double maxRadiusSq = this.discRadius * this.discRadius;
        double searchRadius = this.discRadius + 0.5;

        for (Entity entity : world.getNearbyEntities(discCenter, searchRadius, searchRadius, searchRadius)) {
            if (!(entity instanceof LivingEntity target) || !canAffect(target)) {
                continue;
            }

            Vector toTarget = target.getEyeLocation().toVector().subtract(discCenter.toVector());
            double distAlongNormal = toTarget.dot(discNormal);

            if (Math.abs(distAlongNormal) <= DISC_ENTITY_THICKNESS) {
                double planarDistSq = toTarget.lengthSquared() - (distAlongNormal * distAlongNormal);
                if (planarDistSq <= maxRadiusSq) {
                    this.reusableVelocity.setX(discNormal.getX() * this.knockback * this.discKnockbackMultiplier);
                    this.reusableVelocity.setY(this.discKnockbackVertical);
                    this.reusableVelocity.setZ(discNormal.getZ() * this.knockback * this.discKnockbackMultiplier);
                    GeneralMethods.setVelocity(this, target, this.reusableVelocity);

                    if (this.blindnessEffect != null) {
                        target.addPotionEffect(this.blindnessEffect);
                    }

                    damageIfReady(target, now);
                }
            }
        }
    }

    @Override
    public boolean isCollidable() {
        return this.blockAbilities && this.currentMode != null && !isRemoved();
    }

    @Override
    public double getCollisionRadius() {
        return this.currentMode == Mode.DISC ? this.discRadius : this.domeRadius;
    }

    @Override
    public List<Location> getLocations() {
        List<Location> locations = new ArrayList<>(1);
        if (this.reusableCenterLoc.getWorld() != null) {
            locations.add(this.reusableCenterLoc.clone());
        }
        return locations;
    }

    @Override
    public void handleCollision(Collision collision) {
        CoreAbility other = collision.getAbilitySecond();
        if (other == null || other instanceof SandShield) {
            return;
        }

        Location hit = collision.getLocationSecond();
        if (hit != null && hit.getWorld() != null) {
            hit.getWorld().spawnParticle(Particle.FALLING_DUST, hit, 10, 0.2, 0.2, 0.2, 0.04, SAND_DATA);
            hit.getWorld().playSound(hit, Sound.BLOCK_SAND_HIT, 1.0f, 0.9f);
        }

        if (this.abilityDrain <= 0) {
            return;
        }

        this.durability -= this.abilityDrain;
        if (this.durability <= 0) {
            remove();
        }
    }

    @Override
    public void remove() {
        super.remove();
        this.lastDamageTimes.clear();
        if (bPlayer != null) {
            bPlayer.addCooldown(this);
        }
    }

    @Override
    public boolean isSneakAbility() {
        return true;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return player != null ? player.getLocation() : null;
    }

    @Override
    public String getName() {
        return "SandShield";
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
                "Condense sand into an omnidirectional protective dome or project a focused kinetic disc. Both knock back enemies and arrows and shatter incoming bending attacks."
        );
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString(
                "ExtraAbilities." + getName() + ".Instructions",
                "Hold Sneak (Shift) for full 360-degree dome defense. Left-click to deploy a directional kinetic sand disc."
        );
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 7500L);
        config.define("DomeDuration", 6000L);
        config.define("DiscDuration", 1600L);
        config.define("DomeRadius", 2.8);
        config.define("DiscRadius", 1.8);
        config.define("DiscDistance", 1.4);
        config.define("Damage", 1.0);
        config.define("DamageIntervalMillis", 800L);
        config.define("Knockback", 0.42);
        config.define("KnockbackVertical", 0.18);
        config.define("DiscKnockbackMultiplier", 1.3);
        config.define("DiscKnockbackVertical", 0.2);
        config.define("EarthSourceRange", 3.0);
        config.define("BlindnessTicks", 45);
        config.define("BlindnessAmplifier", 0);
        config.define("SlownessTicks", 45);
        config.define("SlownessAmplifier", 1);
        config.define("CasterSlowTicks", 10);
        config.define("CasterSlowAmplifier", 1);
        config.define("DeflectProjectiles", true);
        config.define("ProjectileMinSpeed", 0.6);
        config.define("BlockAbilities", true);
        config.define("AbilityDurability", 100.0);
        config.define("AbilityDrain", 20.0);
        config.define("RotationSpeed", 18.0);
        config.define("ParticleIntervalTicks", 1);
        config.define("SwirlColor.Red", 235);
        config.define("SwirlColor.Green", 215);
        config.define("SwirlColor.Blue", 160);
        config.save();

        String langPath = "ExtraAbilities." + getName() + ".";
        ConfigManager.languageConfig.get().addDefault(langPath + "Description", "Condense sand into an omnidirectional protective dome or project a focused kinetic disc. Both knock back enemies and arrows and shatter incoming bending attacks.");
        ConfigManager.languageConfig.get().addDefault(langPath + "Instructions", "Hold Sneak (Shift) for full 360-degree dome defense. Left-click to deploy a directional kinetic sand disc.");
        ConfigManager.languageConfig.save();

        registerCollisions();
    }

    private void registerCollisions() {
        CollisionInitializer initializer = ProjectKorra.getCollisionInitializer();
        if (initializer == null) {
            return;
        }

        for (CoreAbility registered : initializer.getLargeAbilities()) {
            if (registered instanceof SandShield) {
                return;
            }
        }
        initializer.addLargeAbility(this);
    }

    @Override
    public void stop() {}
}
