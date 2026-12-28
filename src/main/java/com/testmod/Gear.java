package com.testmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

final class Gear {
    static void armor(ServerLevel level, Zombie z) {
        wear(level, z, EquipmentSlot.HEAD, Items.DIAMOND_HELMET,
                Enchantments.RESPIRATION, 3, Enchantments.AQUA_AFFINITY, 1);
        wear(level, z, EquipmentSlot.CHEST, Items.DIAMOND_CHESTPLATE);
        wear(level, z, EquipmentSlot.LEGS, Items.DIAMOND_LEGGINGS, Enchantments.SWIFT_SNEAK, 3);
        wear(level, z, EquipmentSlot.FEET, Items.DIAMOND_BOOTS,
                Enchantments.FEATHER_FALLING, 4, Enchantments.DEPTH_STRIDER, 3, Enchantments.SOUL_SPEED, 3);
    }


    private static void wear(ServerLevel level, Zombie z, EquipmentSlot slot, Item item, Object... extra) {
        ItemStack stack = make(level, item,
                Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3,
                Enchantments.MENDING, 1, Enchantments.THORNS, 3);
        add(level, stack, extra);
        var materials = level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL);
        var patterns = level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN);
        stack.set(DataComponents.TRIM, new ArmorTrim(
                materials.getOrThrow(TrimMaterials.DIAMOND), patterns.getOrThrow(TrimPatterns.SILENCE)));
        z.setItemSlot(slot, stack);
        z.setDropChance(slot, 0.0F);
    }

    static ItemStack make(ServerLevel level, Item item, Object... enchants) {
        ItemStack stack = new ItemStack(item);
        add(level, stack, enchants);
        return stack;
    }

    /** enchants = key, level, key, level... */
    @SuppressWarnings("unchecked")
    private static void add(ServerLevel level, ItemStack stack, Object... enchants) {
        var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (int i = 0; i < enchants.length; i += 2) {
            var key = (ResourceKey<Enchantment>) enchants[i];
            stack.enchant(lookup.getOrThrow(key), (Integer) enchants[i + 1]);
        }
    }

    static ItemStack mace(ServerLevel l) {
        return make(l, Items.MACE, Enchantments.DENSITY, 5, Enchantments.WIND_BURST, 3,
                Enchantments.FIRE_ASPECT, 2, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1);
    }

    static ItemStack sword(ServerLevel l) {
        return make(l, Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 5, Enchantments.FIRE_ASPECT, 2,
                Enchantments.KNOCKBACK, 1, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1);
    }

    static ItemStack axe(ServerLevel l) {
        return make(l, Items.DIAMOND_AXE, Enchantments.SHARPNESS, 5,
                Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1);
    }

    static ItemStack spear(ServerLevel l) {
        return make(l, Items.DIAMOND_SPEAR, Enchantments.SHARPNESS, 5, Enchantments.LUNGE, 3,
                Enchantments.FIRE_ASPECT, 2, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1);
    }

    static ItemStack bow(ServerLevel l) {
        return make(l, Items.BOW, Enchantments.POWER, 5, Enchantments.PUNCH, 2, Enchantments.FLAME, 1,
                Enchantments.INFINITY, 1, Enchantments.UNBREAKING, 3);
    }
}
