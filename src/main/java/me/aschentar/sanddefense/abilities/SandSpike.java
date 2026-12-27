package me.aschentar.sanddefense.abilities;

import com.projectkorra.projectkorra.GeneralMethods;
import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.region.RegionProtection;
import com.projectkorra.projectkorra.util.DamageHandler;
import com.projectkorra.projectkorra.util.TempBlock;
import me.aschentar.sanddefense.SandConfig;
import me.aschentar.sanddefense.SandDefenseAddon;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sneak at sand and left-click: a spike flies at the target.
 * Sneak while not looking at sand: spikes rise around the bender.
 */
public final class SandSpike extends SandAbility implements AddonAbility {

    private static final BlockData SAND_DATA = Material.SAND.createBlockData();
    // Sandstone does not fall, unlike sand.
    private static final BlockData SPIKE_DATA = Material.SANDSTONE.createBlockData();
    private static final String DESCRIPTION = "Launch a spike of sand or raise a field of spikes around you.";
    private static final String INSTRUCTIONS =
            "Sneak at sand, then left-click to shoot. Sneak while not looking at sand to raise a field.";

    private enum State { PREPARED, FLYING, FIELD }

    private State state;

    private long cooldown;
    private double sourceRange;
    private double range;
    private double speed;
    private double damage;
    private double hitRadius;
    private double knockup;
    private int slowTicks;
    private int slowAmplifier;

    private long fieldCooldown;
    private double fieldRadius;
    private int fieldSpikes;
    private int fieldHeight;
    private double fieldDamage;
    private double fieldKnockup;
    private long fieldWarmup;
    private long fieldRiseInterval;
    private long fieldDuration;

    private Block source;
    private Location location;
    private Location risePoint;
    private Location target;
    private Vector direction = new Vector(0, 1, 0);
    private boolean rising;
    private double travelled;

    private final List<Block> columns = new ArrayList<>();
    private final List<TempBlock> placed = new ArrayList<>();
    private final Set<UUID> damaged = new HashSet<>();
    private int raised;
    private long lastRise;

    /** Called on sneak. */
    public SandSpike(Player player) {
        super(player);

        if (player == null) {
            return;
        }

        SandSpike existing = getAbility(player, SandSpike.class);
        if (existing != null && existing.state != State.PREPARED) {
            return;
        }

        if (!bPlayer.canBend(this) || !bPlayer.canSandbend()) {
            return;
        }

        setFields();

        Block block = player.getTargetBlockExact((int) this.sourceRange, FluidCollisionMode.NEVER);
        boolean atSand = block != null && isSand(block) && !TempBlock.isTempBlock(block)
                && !RegionProtection.isRegionProtected(player, block.getLocation(), this);

        if (existing != null) {
            if (atSand) {
                existing.source = block;
                return;
            }
            existing.remove();
        }

        if (atSand) {
            this.source = block;
            this.state = State.PREPARED;
            start();
        } else {
            if (bPlayer.isOnCooldown("SandSpikeField")) {
                return;
            }
            startField();
        }
    }

    /** Called on left-click: throws the prepared spike. */
    public static void launch(Player player) {
        SandSpike spike = getAbility(player, SandSpike.class);
        if (spike != null && spike.state == State.PREPARED) {
            spike.shoot();
        }
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.sourceRange = config.getDouble("SourceRange");
        this.range = config.getDouble("Range");
        this.speed = Math.max(0.1, config.getDouble("Speed"));
        this.damage = config.getDouble("Damage");
        this.hitRadius = config.getDouble("HitRadius");
        this.knockup = config.getDouble("Knockup");
        this.slowTicks = (int) config.getLong("SlownessTicks");
        this.slowAmplifier = (int) config.getLong("SlownessAmplifier");
        this.fieldCooldown = config.getLong("Field.Cooldown");
        this.fieldRadius = config.getDouble("Field.Radius");
        this.fieldSpikes = (int) config.getLong("Field.Spikes");
        this.fieldHeight = (int) config.getLong("Field.Height");
        this.fieldDamage = config.getDouble("Field.Damage");
        this.fieldKnockup = config.getDouble("Field.Knockup");
        this.fieldWarmup = config.getLong("Field.Warmup");
        this.fieldRiseInterval = config.getLong("Field.RiseInterval");
        this.fieldDuration = config.getLong("Field.Duration");
    }

    private void shoot() {
        this.location = this.source.getLocation().add(0.5, 1.2, 0.5);

        Entity entity = GeneralMethods.getTargetedEntity(this.player, this.range);
        if (entity instanceof LivingEntity living) {
            this.target = living.getLocation().add(0, living.getHeight() / 2, 0);
        } else {
            this.target = this.player.getEyeLocation()
                    .add(this.player.getEyeLocation().getDirection().multiply(this.range));
        }

        // First rise above the source, then fly at the target.
        this.risePoint = this.location.clone();
        this.risePoint.setY(Math.max(this.location.getY() + 1.5, Math.min(this.target.getY(), this.location.getY() + 6)));
        this.rising = true;
        this.state = State.FLYING;
        this.player.getWorld().playSound(this.location, Sound.BLOCK_SAND_BREAK, 1.5f, 0.6f);
        bPlayer.addCooldown(this, this.cooldown);
    }

    private void startField() {
        Location center = this.player.getLocation();
        int radius = (int) Math.ceil(this.fieldRadius);
        List<Block> free = new ArrayList<>();

        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                double distance = Math.sqrt(x * x + z * z);
                if (distance > this.fieldRadius || distance <= 1.5) {
                    continue;
                }
                for (int y = 1; y >= -2; y--) {
                    Block block = center.getBlock().getRelative(x, y, z);
                    if (canGrow(block)) {
                        free.add(block);
                        break;
                    }
                }
            }
        }

        // Spikes go under enemies first, the rest are random.
        for (Entity entity : GeneralMethods.getEntitiesAroundPoint(center, this.fieldRadius)) {
            if (this.columns.size() >= this.fieldSpikes || !isTarget(entity)) {
                continue;
            }
            Location at = entity.getLocation();
            for (Block block : free) {
                if (block.getX() == at.getBlockX() && block.getZ() == at.getBlockZ()) {
                    this.columns.add(block);
                    free.remove(block);
                    break;
                }
            }
        }

        Collections.shuffle(free);
        for (Block block : free) {
            if (this.columns.size() >= this.fieldSpikes) {
                break;
            }
            this.columns.add(block);
        }

        if (this.columns.isEmpty()) {
            return;
        }

        this.state = State.FIELD;
        this.cooldown = this.fieldCooldown;
        start();
        bPlayer.addCooldown("SandSpikeField", this.fieldCooldown);
    }

    private boolean canGrow(Block block) {
        if (!isSand(block) || TempBlock.isTempBlock(block)
                || RegionProtection.isRegionProtected(this.player, block.getLocation(), this)) {
            return false;
        }
        for (int i = 1; i <= this.fieldHeight; i++) {
            if (!block.getRelative(0, i, 0).getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead()) {
            remove();
            return;
        }

        switch (this.state) {
            case PREPARED -> progressPrepared();
            case FLYING -> progressFlying();
            case FIELD -> progressField();
        }
    }

    private void progressPrepared() {
        if (!bPlayer.canBendIgnoreBindsCooldowns(this)
                || !getName().equals(bPlayer.getBoundAbilityName())
                || !player.getWorld().equals(this.source.getWorld())
                || !isSand(this.source)
                || player.getLocation().distance(this.source.getLocation()) > this.sourceRange + 3) {
            remove();
            return;
        }
        player.getWorld().spawnParticle(Particle.BLOCK,
                this.source.getLocation().add(0.5, 1.1, 0.5), 4, 0.25, 0.1, 0.25, SAND_DATA);
    }

    private void progressFlying() {
        if (!player.getWorld().equals(this.location.getWorld())) {
            remove();
            return;
        }

        // Small steps so the spike cannot skip over a target or a wall.
        int steps = (int) Math.ceil(this.speed / 0.4);
        double length = this.speed / steps;

        for (int i = 0; i < steps; i++) {
            if (this.rising && this.location.getY() >= this.risePoint.getY()) {
                this.rising = false;
                this.direction = this.target.toVector().subtract(this.location.toVector()).normalize();
            }
            if (this.rising) {
                this.direction = new Vector(0, 1, 0);
            }

            this.location.add(this.direction.clone().multiply(length));
            this.travelled += length;

            if (this.travelled > this.range || !this.location.getBlock().isPassable()
                    || this.location.getBlock().isLiquid()
                    || RegionProtection.isRegionProtected(player, this.location, this)) {
                crumble();
                return;
            }

            drawSpike();

            for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this.location, this.hitRadius)) {
                if (isTarget(entity)) {
                    hit((LivingEntity) entity, this.damage, this.knockup);
                    crumble();
                    return;
                }
            }
        }
    }

    /** A thin tail of particles behind a denser tip. */
    private void drawSpike() {
        for (int i = 0; i < 4; i++) {
            Location point = this.location.clone().subtract(this.direction.clone().multiply(i * 0.3));
            double spread = 0.04 + i * 0.05;
            point.getWorld().spawnParticle(Particle.BLOCK, point, 5, spread, spread, spread, SAND_DATA);
        }
    }

    private void crumble() {
        this.location.getWorld().spawnParticle(Particle.BLOCK, this.location, 40, 0.3, 0.3, 0.3, SAND_DATA);
        this.location.getWorld().playSound(this.location, Sound.BLOCK_SAND_PLACE, 1.2f, 0.7f);
        remove();
    }

    private void progressField() {
        long elapsed = System.currentTimeMillis() - getStartTime();

        // Warning particles give enemies time to move away.
        if (elapsed < this.fieldWarmup) {
            for (Block block : this.columns) {
                block.getWorld().spawnParticle(Particle.BLOCK,
                        block.getLocation().add(0.5, 1.1, 0.5), 3, 0.3, 0.05, 0.3, SAND_DATA);
            }
            return;
        }

        long now = System.currentTimeMillis();
        if (this.raised < this.fieldHeight) {
            if (now - this.lastRise >= this.fieldRiseInterval) {
                this.lastRise = now;
                rise();
            }
        } else if (now - this.lastRise >= this.fieldDuration) {
            remove();
        }
    }

    private void rise() {
        this.raised++;
        for (Block column : this.columns) {
            Block block = column.getRelative(0, this.raised, 0);
            if (!block.getType().isAir()) {
                continue;
            }
            Location center = block.getLocation().add(0.5, 0, 0.5);
            for (Entity entity : GeneralMethods.getEntitiesAroundPoint(center, 1.2)) {
                if (isTarget(entity) && !this.damaged.contains(entity.getUniqueId())) {
                    hit((LivingEntity) entity, this.fieldDamage, this.fieldKnockup);
                }
            }
            this.placed.add(new TempBlock(block, SPIKE_DATA));
            block.getWorld().spawnParticle(Particle.BLOCK, center, 10, 0.3, 0.3, 0.3, SAND_DATA);
        }
        this.columns.get(0).getWorld().playSound(player.getLocation(), Sound.BLOCK_SAND_BREAK, 1.5f, 0.5f);
    }

    private boolean isTarget(Entity entity) {
        if (!(entity instanceof LivingEntity) || entity instanceof ArmorStand
                || entity.getUniqueId().equals(player.getUniqueId())) {
            return false;
        }
        return !(entity instanceof Player other && other.getGameMode() == GameMode.SPECTATOR);
    }

    private void hit(LivingEntity entity, double amount, double lift) {
        this.damaged.add(entity.getUniqueId());
        DamageHandler.damageEntity(entity, amount, this);
        GeneralMethods.setVelocity(this, entity, new Vector(0, lift, 0));
        entity.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, this.slowTicks, this.slowAmplifier));
    }

    @Override
    public void remove() {
        for (TempBlock block : this.placed) {
            block.revertBlock();
        }
        this.placed.clear();
        super.remove();
    }

    @Override
    public boolean isCollidable() {
        return this.state == State.FLYING;
    }

    @Override
    public double getCollisionRadius() {
        return this.hitRadius;
    }

    @Override
    public Location getLocation() {
        if (this.state == State.FLYING) {
            return this.location;
        }
        if (this.state == State.PREPARED) {
            return this.source.getLocation();
        }
        return player != null ? player.getLocation() : null;
    }

    @Override
    public long getCooldown() {
        return this.cooldown;
    }

    @Override
    public String getName() {
        return "SandSpike";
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
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.SandSpike.Description", DESCRIPTION);
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.SandSpike.Instructions", INSTRUCTIONS);
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 1500L);
        config.define("SourceRange", 10.0);
        config.define("Range", 20.0);
        config.define("Speed", 1.2);
        config.define("Damage", 3.0);
        config.define("HitRadius", 1.0);
        config.define("Knockup", 0.4);
        config.define("SlownessTicks", 30L);
        config.define("SlownessAmplifier", 1L);
        config.define("Field.Cooldown", 8000L);
        config.define("Field.Radius", 6.0);
        config.define("Field.Spikes", 9L);
        config.define("Field.Height", 2L);
        config.define("Field.Damage", 2.0);
        config.define("Field.Knockup", 0.7);
        config.define("Field.Warmup", 400L);
        config.define("Field.RiseInterval", 100L);
        config.define("Field.Duration", 1500L);
        config.save();

        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.SandSpike.Description", DESCRIPTION);
        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.SandSpike.Instructions", INSTRUCTIONS);
        ConfigManager.languageConfig.save();
    }

    @Override
    public void stop() {
        for (TempBlock block : this.placed) {
            block.revertBlock();
        }
    }
}
