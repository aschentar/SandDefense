package me.aschentar.sanddefense.abilities;

import com.projectkorra.projectkorra.GeneralMethods;
import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.attribute.Attribute;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.region.RegionProtection;
import me.aschentar.sanddefense.SandConfig;
import me.aschentar.sanddefense.SandDefenseAddon;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class DuneDrift extends SandAbility implements AddonAbility {

    private enum Mode {
        DASH,
        SURF,
        FINISHING
    }

    private static final BlockData SAND_BLOCK_DATA = Material.SAND.createBlockData();
    private static final BlockData RED_SAND_BLOCK_DATA = Material.RED_SAND.createBlockData();


    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute(Attribute.DURATION)
    private long duration;

    @Attribute(Attribute.SPEED)
    private double surfSpeed;

    @Attribute("DashForce")
    private double dashForce;

    @Attribute(Attribute.HEIGHT)
    private double hoverHeight;

    private int offSandTicks;
    private boolean requireSneak;
    private double dashMinVertical;
    private int dashTicks;
    private double rayStartOffset;
    private double rayLength;
    private double maxStepUp;
    private double sandReach;
    private int trailLifetime;
    private int maxTrailBlocks;
    private int dashTrailPerTick;
    private int surfTrailPerTick;
    private boolean cooldownAdded = false;

    private Mode currentMode;
    private int dashTicksRemaining;
    private int soundCounter;
    private int graceTicks;
    private int jumpFreeTicks;

    private double lastY;
    private boolean hasLastY;

    private BlockData trailData = SAND_BLOCK_DATA;

    private final List<TrailBlock> trailBlocks = new ArrayList<>();
    private final Location reusablePlayerLoc = new Location(null, 0, 0, 0);
    private final Location reusableParticleLoc = new Location(null, 0, 0, 0);
    private final Vector reusableVelocity = new Vector();

    private static final class TrailBlock {
        private final BlockDisplay display;
        private final float startSize;
        private final float driftX;
        private final float driftZ;
        private final float fall;
        private int age = 0;
        private boolean falling = false;

        private TrailBlock(BlockDisplay display, float startSize, float driftX, float driftZ, float fall) {
            this.display = display;
            this.startSize = startSize;
            this.driftX = driftX;
            this.driftZ = driftZ;
            this.fall = fall;
        }
    }

    public DuneDrift(Player player) {
        this(player, false);
    }

    public DuneDrift(Player player, boolean isClick) {
        super(player);

        if (player == null) {
            return;
        }

        if (!bPlayer.canBend(this) || !bPlayer.canSandbend()) {
            return;
        }

        DuneDrift runningAbility = getAbility(player, DuneDrift.class);
        if (runningAbility != null) {
            if (runningAbility.currentMode == Mode.FINISHING) {
                return;
            }
            if (isClick && runningAbility.currentMode == Mode.SURF) {
                runningAbility.triggerDashFromSurf();
            } else if (!isClick && runningAbility.currentMode == Mode.SURF && !runningAbility.requireSneak) {
                runningAbility.finish();
            }
            return;
        }

        setFields();

        player.getLocation(this.reusablePlayerLoc);
        if (!isSandBelow(this.reusablePlayerLoc)) {
            return;
        }

        if (RegionProtection.isRegionProtected(player, this.reusablePlayerLoc, this)) {
            return;
        }

        this.currentMode = isClick ? Mode.DASH : Mode.SURF;
        this.graceTicks = this.offSandTicks;
        this.reusableParticleLoc.setWorld(this.reusablePlayerLoc.getWorld());

        if (this.currentMode == Mode.DASH) {
            initiateDash();
        }

        start();
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.duration = config.getLong("Duration");
        this.surfSpeed = config.getDouble("SurfSpeed");
        this.dashForce = config.getDouble("DashForce");
        this.hoverHeight = config.getDouble("HoverHeight");
        this.offSandTicks = config.getInt("OffSandTicks");
        this.requireSneak = config.getBoolean("RequireSneak");
        this.dashMinVertical = config.getDouble("DashMinVertical");
        this.dashTicks = Math.max(1, config.getInt("DashTicks"));
        this.rayStartOffset = config.getDouble("RayStartOffset");
        this.rayLength = config.getDouble("RayLength");
        this.maxStepUp = config.getDouble("MaxStepUp");
        this.sandReach = config.getDouble("SandReach");
        this.trailLifetime = Math.max(3, config.getInt("TrailLifetimeTicks"));
        this.maxTrailBlocks = Math.max(0, config.getInt("MaxTrailBlocks"));
        this.dashTrailPerTick = Math.max(0, config.getInt("DashTrailPerTick"));
        this.surfTrailPerTick = Math.max(0, config.getInt("SurfTrailPerTick"));
    }

    private RayTraceResult rayDown(World world, double x, double y, double z) {
        Location start = new Location(world, x, y + this.rayStartOffset, z);
        return world.rayTraceBlocks(start, new Vector(0, -1, 0), this.rayLength, FluidCollisionMode.NEVER, true);
    }

    private boolean isSandHit(RayTraceResult hit) {
        return hit != null && hit.getHitBlock() != null && isSand(hit.getHitBlock());
    }

    private boolean isSandBelow(Location loc) {
        RayTraceResult hit = rayDown(loc.getWorld(), loc.getX(), loc.getY(), loc.getZ());
        return isSandHit(hit) && (loc.getY() - hit.getHitPosition().getY()) <= this.sandReach;
    }

    private void updateTrailData(RayTraceResult hit) {
        if (hit == null || hit.getHitBlock() == null) {
            return;
        }
        Material type = hit.getHitBlock().getType();
        this.trailData = type.name().contains("RED") ? RED_SAND_BLOCK_DATA : SAND_BLOCK_DATA;
    }

    private void initiateDash() {
        player.getLocation(this.reusablePlayerLoc);

        double yawRad = Math.toRadians(this.reusablePlayerLoc.getYaw());
        double pitchRad = Math.toRadians(this.reusablePlayerLoc.getPitch());
        double cosPitch = Math.cos(pitchRad);

        double dirX = -Math.sin(yawRad) * cosPitch;
        double dirY = -Math.sin(pitchRad);
        double dirZ = Math.cos(yawRad) * cosPitch;

        this.reusableVelocity.setX(dirX * this.dashForce);
        this.reusableVelocity.setY(Math.max(this.dashMinVertical, dirY * this.dashForce * 0.5));
        this.reusableVelocity.setZ(dirZ * this.dashForce);

        GeneralMethods.setVelocity(this, player, this.reusableVelocity);
        player.setFallDistance(0.0f);

        World world = this.reusablePlayerLoc.getWorld();
        if (world != null) {
            world.playSound(this.reusablePlayerLoc, Sound.BLOCK_SAND_BREAK, 1.2f, 0.8f);
            world.playSound(this.reusablePlayerLoc, Sound.ENTITY_BREEZE_SHOOT, 0.8f, 1.2f);

            this.reusableParticleLoc.set(this.reusablePlayerLoc.getX(), this.reusablePlayerLoc.getY() + 0.2, this.reusablePlayerLoc.getZ());
            world.spawnParticle(Particle.FALLING_DUST, this.reusableParticleLoc, 20, 0.4, 0.2, 0.4, 0.05, this.trailData);
        }

        this.dashTicksRemaining = this.dashTicks;
    }

    private void triggerDashFromSurf() {
        initiateDash();
        this.currentMode = Mode.DASH;
    }

    @Override
    public void progress() {
        if (this.currentMode == Mode.FINISHING) {
            tickTrailBlocks();
            if (this.trailBlocks.isEmpty()) {
                remove();
            }
            return;
        }

        if (!player.isOnline() || player.isDead() || !bPlayer.canBend(this)) {
            finish();
            return;
        }

        if (this.currentMode == Mode.SURF && this.requireSneak && !player.isSneaking()) {
            finish();
            return;
        }

        if (System.currentTimeMillis() - getStartTime() > this.duration) {
            finish();
            return;
        }

        player.getLocation(this.reusablePlayerLoc);

        this.reusableParticleLoc.set(this.reusablePlayerLoc.getX(), this.reusablePlayerLoc.getY() + player.getEyeHeight(), this.reusablePlayerLoc.getZ());
        if (this.reusableParticleLoc.getBlock().isLiquid()) {
            finish();
            return;
        }

        World world = this.reusablePlayerLoc.getWorld();
        if (world == null) {
            finish();
            return;
        }

        int chunkX = this.reusablePlayerLoc.getBlockX() >> 4;
        int chunkZ = this.reusablePlayerLoc.getBlockZ() >> 4;
        if (!world.isChunkLoaded(chunkX, chunkZ)) {
            finish();
            return;
        }

        if (RegionProtection.isRegionProtected(player, this.reusablePlayerLoc, this)) {
            finish();
            return;
        }

        tickTrailBlocks();

        if (this.currentMode == Mode.DASH) {
            progressDash();
        } else {
            progressSurf();
        }
    }

    private void progressDash() {
        player.setFallDistance(0.0f);

        Vector vel = player.getVelocity();
        double horizontal = Math.sqrt(vel.getX() * vel.getX() + vel.getZ() * vel.getZ());
        if (horizontal > 0.05) {
            spawnTrailBlocks(vel.getX() / horizontal, vel.getZ() / horizontal, this.dashTrailPerTick);
        }

        this.dashTicksRemaining--;
        if (this.dashTicksRemaining <= 0) {
            finish();
        }
    }

    private void progressSurf() {
        player.setFallDistance(0.0f);

        World world = this.reusablePlayerLoc.getWorld();
        double x = this.reusablePlayerLoc.getX();
        double y = this.reusablePlayerLoc.getY();
        double z = this.reusablePlayerLoc.getZ();

        double yawRad = Math.toRadians(this.reusablePlayerLoc.getYaw());
        double dirX = -Math.sin(yawRad);
        double dirZ = Math.cos(yawRad);

        RayTraceResult underHit = rayDown(world, x, y, z);
        boolean onSand = isSandHit(underHit) && (y - underHit.getHitPosition().getY()) <= this.sandReach;

        if (onSand) {
            this.graceTicks = this.offSandTicks;
            updateTrailData(underHit);
        } else {
            this.graceTicks--;
            if (this.graceTicks < 0) {
                finish();
                return;
            }
        }

        double groundY = Double.NaN;
        if (underHit != null) {
            groundY = underHit.getHitPosition().getY();
        }

        double lookAhead = this.surfSpeed + 0.35;
        RayTraceResult aheadHit = rayDown(world, x + dirX * lookAhead, y, z + dirZ * lookAhead);
        if (aheadHit != null) {
            double aheadY = aheadHit.getHitPosition().getY();
            if (aheadY - y <= this.maxStepUp && (Double.isNaN(groundY) || aheadY > groundY)) {
                groundY = aheadY;
            }
        }

        double dy = this.hasLastY ? y - this.lastY : 0.0;
        this.lastY = y;
        this.hasLastY = true;

        double naturalVy = Math.max(-3.0, Math.min(1.0, (dy - 0.08) * 0.98));
        double vy;

        if (this.jumpFreeTicks > 0) {
            this.jumpFreeTicks--;
            vy = naturalVy;
        } else if (!Double.isNaN(groundY)) {
            double err = (groundY + this.hoverHeight) - y;
            if (dy > 0.2 && err < -0.1) {
                this.jumpFreeTicks = 8;
                vy = naturalVy;
            } else {
                vy = Math.max(-0.35, Math.min(0.42, err * 0.45));
            }
        } else {
            vy = naturalVy;
        }

        this.reusableVelocity.setX(dirX * this.surfSpeed);
        this.reusableVelocity.setY(vy);
        this.reusableVelocity.setZ(dirZ * this.surfSpeed);

        GeneralMethods.setVelocity(this, player, this.reusableVelocity);

        spawnTrailBlocks(dirX, dirZ, this.surfTrailPerTick);

        this.soundCounter++;
        if (this.soundCounter % 4 == 0) {
            world.playSound(this.reusablePlayerLoc, Sound.BLOCK_SAND_STEP, 0.7f, 1.1f);
        }
    }

    private void spawnTrailBlocks(double dirX, double dirZ, int count) {
        World world = this.reusablePlayerLoc.getWorld();
        if (world == null) {
            return;
        }

        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        double baseX = this.reusablePlayerLoc.getX();
        double baseY = this.reusablePlayerLoc.getY();
        double baseZ = this.reusablePlayerLoc.getZ();

        for (int i = 0; i < count; i++) {
            if (this.trailBlocks.size() >= this.maxTrailBlocks) {
                return;
            }

            double back = 0.4 + rnd.nextDouble() * 1.0;
            double lateral = (rnd.nextDouble() - 0.5) * 0.8;

            double px = baseX - dirX * back + (-dirZ) * lateral;
            double pz = baseZ - dirZ * back + dirX * lateral;
            double py = baseY + 0.1 + rnd.nextDouble() * 0.35;

            float size = 0.22f + rnd.nextFloat() * 0.2f;
            float rx = rnd.nextFloat() * 6.28f;
            float ry = rnd.nextFloat() * 6.28f;
            float rz = rnd.nextFloat() * 6.28f;
            BlockData data = this.trailData;

            Location spawnLoc = new Location(world, px, py, pz);
            BlockDisplay display = world.spawn(spawnLoc, BlockDisplay.class, d -> {
                d.setBlock(data);
                d.setPersistent(false);
                d.setShadowRadius(0.0f);
                d.setShadowStrength(0.0f);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(this.trailLifetime - 2);
                d.setTransformation(new Transformation(
                        new Vector3f(-size / 2.0f, -size / 2.0f, -size / 2.0f),
                        new Quaternionf().rotateXYZ(rx, ry, rz),
                        new Vector3f(size, size, size),
                        new Quaternionf()
                ));
            });

            float drift = 0.4f + rnd.nextFloat() * 0.5f;
            float driftX = (float) (-dirX * drift);
            float driftZ = (float) (-dirZ * drift);
            float fall = 0.6f + rnd.nextFloat() * 0.3f;

            this.trailBlocks.add(new TrailBlock(display, size, driftX, driftZ, fall));
        }
    }

    private void startFall(TrailBlock block) {
        if (block.falling || !block.display.isValid()) {
            return;
        }
        block.falling = true;

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        float end = 0.04f;

        block.display.setInterpolationDelay(0);
        block.display.setInterpolationDuration(this.trailLifetime - 2);
        block.display.setTransformation(new Transformation(
                new Vector3f(-end / 2.0f + block.driftX, -end / 2.0f - block.fall, -end / 2.0f + block.driftZ),
                new Quaternionf().rotateXYZ(rnd.nextFloat() * 6.28f, rnd.nextFloat() * 6.28f, rnd.nextFloat() * 6.28f),
                new Vector3f(end, end, end),
                new Quaternionf()
        ));
    }

    private void tickTrailBlocks() {
        Iterator<TrailBlock> iterator = this.trailBlocks.iterator();
        while (iterator.hasNext()) {
            TrailBlock block = iterator.next();
            block.age++;

            if (!block.display.isValid()) {
                iterator.remove();
                continue;
            }

            if (block.age == 1) {
                startFall(block);
            }

            if (block.age >= this.trailLifetime) {
                block.display.remove();
                iterator.remove();
            }
        }
    }

    private void finish() {
        if (this.currentMode == Mode.FINISHING) {
            return;
        }

        this.currentMode = Mode.FINISHING;
        addCooldownOnce();

        for (TrailBlock block : this.trailBlocks) {
            startFall(block);
        }

        if (this.trailBlocks.isEmpty()) {
            remove();
        }
    }

    private void addCooldownOnce() {
        if (!this.cooldownAdded && bPlayer != null) {
            this.cooldownAdded = true;
            bPlayer.addCooldown(this);
        }
    }

    private void clearTrailBlocks() {
        for (TrailBlock block : this.trailBlocks) {
            if (block.display.isValid()) {
                block.display.remove();
            }
        }
        this.trailBlocks.clear();
    }

    @Override
    public void remove() {
        if (isRemoved()) {
            return;
        }

        super.remove();
        clearTrailBlocks();
        addCooldownOnce();
    }

    @Override
    public boolean isSneakAbility() {
        return true;
    }

    @Override
    public boolean isHarmlessAbility() {
        return true;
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
        return "DuneDrift";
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
                "Harness sand currents to traverse terrain with rapid bursts and fluid dune surfing."
        );
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString(
                "ExtraAbilities." + getName() + ".Instructions",
                "Left-click on sand to dash forward. Press Sneak (Shift) on sand to engage surfing, and press Sneak again to disengage."
        );
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 6000L);
        config.define("Duration", 6000L);
        config.define("SurfSpeed", 0.5);
        config.define("DashForce", 2.1);
        config.define("HoverHeight", 0.5);
        config.define("OffSandTicks", 6);
        config.define("RequireSneak", false);
        config.define("DashMinVertical", 0.32);
        config.define("DashTicks", 8);
        config.define("RayStartOffset", 0.6);
        config.define("RayLength", 3.6);
        config.define("MaxStepUp", 1.1);
        config.define("SandReach", 1.6);
        config.define("TrailLifetimeTicks", 12);
        config.define("MaxTrailBlocks", 28);
        config.define("DashTrailPerTick", 3);
        config.define("SurfTrailPerTick", 2);
        config.save();

        String langPath = "ExtraAbilities." + getName() + ".";
        ConfigManager.languageConfig.get().addDefault(langPath + "Description", "Harness sand currents to traverse terrain with rapid bursts and fluid dune surfing.");
        ConfigManager.languageConfig.get().addDefault(langPath + "Instructions", "Left-click on sand to dash forward. Press Sneak (Shift) on sand to engage surfing, and press Sneak again to disengage.");
        ConfigManager.languageConfig.save();
    }

    @Override
    public void stop() {}
}
