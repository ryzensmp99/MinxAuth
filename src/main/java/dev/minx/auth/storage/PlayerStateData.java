package dev.minx.auth.storage;

import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

public final class PlayerStateData {

    private final ItemStack[] contents;
    private final ItemStack[] armorContents;
    private final ItemStack offHand;
    private final int level;
    private final float exp;
    private final int totalExperience;
    private final Location location;

    public PlayerStateData(
            ItemStack[] contents,
            ItemStack[] armorContents,
            ItemStack offHand,
            int level,
            float exp,
            int totalExperience,
            Location location
    ) {
        this.contents = contents;
        this.armorContents = armorContents;
        this.offHand = offHand;
        this.level = level;
        this.exp = exp;
        this.totalExperience = totalExperience;
        this.location = location;
    }

    public ItemStack[] getContents() {
        return contents;
    }

    public ItemStack[] getArmorContents() {
        return armorContents;
    }

    public ItemStack getOffHand() {
        return offHand;
    }

    public int getLevel() {
        return level;
    }

    public float getExp() {
        return exp;
    }

    public int getTotalExperience() {
        return totalExperience;
    }

    public Location getLocation() {
        return location;
    }
}
