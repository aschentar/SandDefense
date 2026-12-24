package me.aschentar.sanddefense.abilities;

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
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

public final class SandStep extends SandAbility implements AddonAbility {

    private static final BlockData SAND_DATA = Material.SAND.createBlockData();
    private static final String DESCRIPTION = "Crumble into sand and reappear elsewhere on the same stretch of sand.";
    private static final String INSTRUCTIONS = "Stand on sand, look at sand and sneak.";

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute(Attribute.RANGE)
    private double range;

    private long delay;
    private Location destination;
    private Location origin;
    private long arrivedAt;
    private boolean hidden;
    /** Sand surface points from the player to the destination, used for the trail. */
    private final List<Location> trail = new ArrayList<>();

    private static final long VORTEX_MILLIS = 400L;

    public SandStep(Player player) {
        super(player);

        if (player == null || hasAbility(player, SandStep.class)) {
            return;
        }

        if (!bPlayer.canBend(this) || !bPlayer.canSandbend() || player.isInsideVehicle()) {
            return;
        }

        setFields();

        Block target = player.getTargetBlockExact((int) this.range, FluidCollisionMode.ALWAYS);
        if (target == null || !SandAbility.isSand(target)) {
            return;
        }

        Location location = target.getLocation().add(0.5, 1.0, 0.5);
        if (!canReach(location)) {
            return;
        }

        this.destination = location;
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_SAND_BREAK, 1.5f, 0.6f);
        this.origin = player.getLocation();
        start();
        hide();
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.range = Math.max(1.0, config.getDouble("Range"));
        this.delay = config.getLong("Delay");
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || player.isInsideVehicle()
                || !player.getWorld().equals(this.destination.getWorld())) {
            remove();
            return;
        }

        long now = System.currentTimeMillis();
        if (this.arrivedAt > 0) {
            double done = (double) (now - this.arrivedAt) / VORTEX_MILLIS;
            if (done >= 1.0) {
                remove();
            } else {
                vortex(done);
            }
            return;
        }

        double done = this.delay > 0 ? Math.min(1.0, (double) (now - getStartTime()) / this.delay) : 1.0;
        column(done);
        runTrail(done);

        if (done < 1.0) {
            return;
        }

        // Checked again: the player may have moved and blocks may have changed.
        if (!canReach(this.destination)) {
            remove();
            return;
        }

        Location arrival = this.destination.clone();
        arrival.setYaw(player.getLocation().getYaw());
        arrival.setPitch(player.getLocation().getPitch());
        if (!player.teleport(arrival)) {
            remove();
            return;
        }

        player.setFallDistance(0);
        show();
        arrival.getWorld().playSound(arrival, Sound.BLOCK_SAND_PLACE, 1.5f, 0.7f);
        this.arrivedAt = now;
    }

    /** A column of sand that settles where the bender stood. */
    private void column(double done) {
        double height = 1.8 * (1.0 - done);
        this.origin.getWorld().spawnParticle(Particle.BLOCK, this.origin.clone().add(0, height / 2, 0),
                25, 0.25, height / 4, 0.25, SAND_DATA);
    }

    /** A ripple of sand running towards the destination. */
    private void runTrail(double done) {
        if (this.trail.isEmpty()) {
            return;
        }
        int head = (int) Math.round(done * (this.trail.size() - 1));
        for (int i = Math.max(0, head - 4); i <= head; i++) {
            Location point = this.trail.get(i);
            point.getWorld().spawnParticle(Particle.BLOCK, point, 6, 0.2, 0.1, 0.2, SAND_DATA);
        }
    }

    /** A rising spiral around the bender on arrival. */
    private void vortex(double done) {
        Location base = this.destination;
        for (int arm = 0; arm < 3; arm++) {
            double angle = done * 4 * Math.PI + arm * 2 * Math.PI / 3;
            double radius = 0.9 - 0.4 * done;
            base.getWorld().spawnParticle(Particle.BLOCK,
                    base.clone().add(Math.cos(angle) * radius, 2.0 * done, Math.sin(angle) * radius),
                    8, 0.08, 0.15, 0.08, SAND_DATA);
        }
    }

    private void hide() {
        for (Player viewer : player.getServer().getOnlinePlayers()) {
            if (!viewer.equals(player)) {
                viewer.hidePlayer(SandDefenseAddon.getInstance(), player);
            }
        }
        this.hidden = true;
    }

    private void show() {
        if (!this.hidden) {
            return;
        }
        for (Player viewer : player.getServer().getOnlinePlayers()) {
            if (!viewer.equals(player)) {
                viewer.showPlayer(SandDefenseAddon.getInstance(), player);
            }
        }
        this.hidden = false;
    }

    /** True if an unbroken walkable strip of sand leads from the player to the point. */
    private boolean canReach(Location to) {
        Location from = player.getLocation();
        Vector path = to.toVector().subtract(from.toVector()).setY(0);
        double distance = path.length();
        if (distance > this.range + 1) {
            return false;
        }

        Block current = sandUnder(from.clone().subtract(0, 0.1, 0).getBlock());
        if (current == null) {
            return false;
        }

        this.trail.clear();
        int steps = Math.max(1, (int) Math.ceil(distance / 0.25));
        for (int i = 1; i <= steps; i++) {
            Location point = from.clone().add(path.clone().multiply((double) i / steps));
            Block next = sandUnder(point.getWorld().getBlockAt(point.getBlockX(), current.getY(), point.getBlockZ()));
            if (next == null || RegionProtection.isRegionProtected(player, next.getLocation(), this)) {
                return false;
            }
            current = next;
            this.trail.add(new Location(point.getWorld(), point.getX(), next.getY() + 1.1, point.getZ()));
        }

        return current.getY() == to.getBlockY() - 1;
    }

    /** Sand with room for a player on it, at most one block above or below the given block. */
    private Block sandUnder(Block block) {
        for (Block candidate : new Block[] {block, block.getRelative(BlockFace.UP), block.getRelative(BlockFace.DOWN)}) {
            Block feet = candidate.getRelative(BlockFace.UP);
            if (SandAbility.isSand(candidate) && isFree(feet) && isFree(feet.getRelative(BlockFace.UP))) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean isFree(Block block) {
        return block.isPassable() && !block.isLiquid();
    }

    @Override
    public void remove() {
        if (isRemoved()) {
            return;
        }

        super.remove();
        show();
        bPlayer.addCooldown(this);
    }

    @Override
    public long getCooldown() {
        return this.cooldown;
    }

    @Override
    public Location getLocation() {
        return player != null ? player.getLocation() : null;
    }

    @Override
    public String getName() {
        return "SandStep";
    }

    @Override
    public boolean isHarmlessAbility() {
        return true;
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
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.SandStep.Description", DESCRIPTION);
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString("ExtraAbilities.SandStep.Instructions", INSTRUCTIONS);
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 8000L);
        config.define("Range", 15.0);
        config.define("Delay", 500L);
        config.save();

        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.SandStep.Description", DESCRIPTION);
        ConfigManager.languageConfig.get().addDefault("ExtraAbilities.SandStep.Instructions", INSTRUCTIONS);
        ConfigManager.languageConfig.save();
    }

    @Override
    public void stop() {}
}
