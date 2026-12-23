package me.aschentar.sanddefense.abilities;

import com.projectkorra.projectkorra.ability.AddonAbility;
import com.projectkorra.projectkorra.ability.SandAbility;
import com.projectkorra.projectkorra.attribute.Attribute;
import com.projectkorra.projectkorra.configuration.ConfigManager;
import com.projectkorra.projectkorra.earthbending.EarthArmor;
import com.projectkorra.projectkorra.util.TempArmor;
import me.aschentar.sanddefense.SandConfig;
import me.aschentar.sanddefense.SandDefenseAddon;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class SandArmor extends SandAbility implements AddonAbility {

    private static final BlockData SAND_DATA = Material.SAND.createBlockData();

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute(Attribute.DURATION)
    private long duration;

    private int effectRefreshTicks;
    private int particleIntervalTicks;
    private Color armorColor;
    private PotionEffect speedEffect;
    private PotionEffect resistanceEffect;

    private TempArmor tempArmor;
    private int tickCounter = 0;

    public SandArmor(Player player) {
        super(player);

        if (player == null) {
            return;
        }

        if (!bPlayer.canBendIgnoreCooldowns(this) || !bPlayer.canSandbend()) {
            return;
        }

        if (hasAbility(player, SandArmor.class)) {
            return;
        }

        EarthArmor earthArmor = getAbility(player, EarthArmor.class);
        if (earthArmor != null) {
            earthArmor.remove();
        }

        setFields();
        applySandArmor();
        start();
    }

    private void setFields() {
        SandConfig config = new SandConfig(getName());
        this.cooldown = config.getLong("Cooldown");
        this.duration = config.getLong("Duration");
        this.effectRefreshTicks = Math.max(1, config.getInt("EffectRefreshTicks"));
        this.particleIntervalTicks = Math.max(1, config.getInt("ParticleIntervalTicks"));
        this.armorColor = SandConfig.dustColor();

        int effectTicks = config.getInt("EffectDurationTicks");
        this.speedEffect = createEffect(PotionEffectType.SPEED, effectTicks, config.getInt("SpeedAmplifier"));
        this.resistanceEffect = createEffect(PotionEffectType.RESISTANCE, effectTicks, config.getInt("ResistanceAmplifier"));
    }

    private PotionEffect createEffect(PotionEffectType type, int ticks, int amplifier) {
        if (ticks <= 0 || amplifier < 0) {
            return null;
        }
        return new PotionEffect(type, ticks, amplifier, false, false, true);
    }

    private void applySandArmor() {
        ItemStack boots = createColoredPiece(Material.LEATHER_BOOTS);
        ItemStack leggings = createColoredPiece(Material.LEATHER_LEGGINGS);
        ItemStack chestplate = createColoredPiece(Material.LEATHER_CHESTPLATE);
        ItemStack helmet = createColoredPiece(Material.LEATHER_HELMET);

        ItemStack[] armorPieces = new ItemStack[]{boots, leggings, chestplate, helmet};
        this.tempArmor = new TempArmor(player, this.duration, this, armorPieces);
        this.tempArmor.setRemovesAbilityOnForceRevert(true);
    }

    private ItemStack createColoredPiece(Material material) {
        ItemStack item = new ItemStack(material);
        LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        if (meta != null) {
            meta.setColor(this.armorColor);
            meta.displayName(Component.text("Sand Armor", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            meta.setUnbreakable(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !bPlayer.canBendIgnoreCooldowns(this)) {
            remove();
            return;
        }

        if (System.currentTimeMillis() - getStartTime() > this.duration) {
            remove();
            return;
        }

        this.tickCounter++;

        if (this.tickCounter % this.effectRefreshTicks == 0) {
            applyEffect(this.speedEffect);
            applyEffect(this.resistanceEffect);
        }

        if (this.tickCounter % this.particleIntervalTicks == 0) {
            player.getWorld().spawnParticle(
                    Particle.FALLING_DUST,
                    player.getX(),
                    player.getY() + 1.0,
                    player.getZ(),
                    3,
                    0.25, 0.4, 0.25,
                    0.0,
                    SAND_DATA
            );
        }
    }

    private void applyEffect(PotionEffect effect) {
        if (effect == null) {
            return;
        }

        PotionEffect current = player.getPotionEffect(effect.getType());
        if (current != null) {
            boolean stronger = current.getAmplifier() > effect.getAmplifier();
            boolean sameButLonger = current.getAmplifier() == effect.getAmplifier()
                    && (current.getDuration() < 0 || current.getDuration() > effect.getDuration());
            if (stronger || sameButLonger) {
                return;
            }
        }

        player.addPotionEffect(effect);
    }

    @Override
    public void remove() {
        if (isRemoved()) {
            return;
        }

        super.remove();

        if (this.tempArmor != null) {
            TempArmor armorToRevert = this.tempArmor;
            this.tempArmor = null;
            if (TempArmor.getTempArmorList(player).contains(armorToRevert)) {
                armorToRevert.revert();
            }
        }

        if (bPlayer != null) {
            bPlayer.addCooldown(this, this.cooldown);
        }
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
        return "SandArmor";
    }

    @Override
    public boolean isHiddenAbility() {
        return false;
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
        return ConfigManager.languageConfig.get().getString(
                "ExtraAbilities." + getName() + ".Description",
                "Encase yourself in reinforced sand armor, granting increased movement speed and resistance to physical attacks."
        );
    }

    @Override
    public String getInstructions() {
        return ConfigManager.languageConfig.get().getString(
                "ExtraAbilities." + getName() + ".Instructions",
                "Sneak (Shift) while standing on sand or sandstone to equip the armor."
        );
    }

    @Override
    public void load() {
        SandConfig config = new SandConfig(getName());
        config.define("Cooldown", 20000L);
        config.define("Duration", 30000L);
        config.define("SpeedAmplifier", 0);
        config.define("ResistanceAmplifier", 0);
        config.define("EffectDurationTicks", 40);
        config.define("EffectRefreshTicks", 20);
        config.define("ParticleIntervalTicks", 3);
        config.save();

        String langPath = "ExtraAbilities." + getName() + ".";
        ConfigManager.languageConfig.get().addDefault(langPath + "Description", "Encase yourself in reinforced sand armor, granting increased movement speed and resistance to physical attacks.");
        ConfigManager.languageConfig.get().addDefault(langPath + "Instructions", "Sneak (Shift) while standing on sand or sandstone to equip the armor.");
        ConfigManager.languageConfig.save();
    }

    @Override
    public void stop() {}
}
