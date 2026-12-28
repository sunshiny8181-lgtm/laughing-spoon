package com.testmod;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Drives one zombie. Vanilla goals are removed so every move comes from here. */
final class Fighter {
    private final Zombie z;
    private final Style style;
    private int age, attackCd, moveCd, healCd, heals = 3, strafeDir = 1, cartFuse;
    private boolean airborne;
    private Entity cart;

    Fighter(Zombie zombie, Style style) {
        this.z = zombie;
        this.style = style;
        z.removeAllGoals(goal -> true);
    }

    static Zombie spawn(ServerLevel level, Vec3 pos, float yaw, Style style) {
        Zombie z = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        if (z == null) return null;
        Vec3 ahead = Vec3.directionFromRotation(0, yaw).scale(6);
        Vec3 at = pos.add(ahead);
        if (!level.noCollision(z.getType().getDimensions().makeBoundingBox(at))) at = pos;
        z.snapTo(at.x, at.y, at.z, yaw + 180, 0);
        z.setBaby(false);
        z.setCanPickUpLoot(false);
        z.setPersistenceRequired();
        z.addTag(style.tag());
        set(z, Attributes.MAX_HEALTH, 40);
        set(z, Attributes.MOVEMENT_SPEED, 0.32);
        set(z, Attributes.ATTACK_DAMAGE, 1);
        set(z, Attributes.FOLLOW_RANGE, 64);
        set(z, Attributes.FALL_DAMAGE_MULTIPLIER, 0);
        set(z, Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0);
        z.setHealth(40);
        z.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
        Gear.armor(level, z);
        ItemStack weapon = switch (style) {
            case MACE, SPEARMACE -> Gear.mace(level);
            case SPEAR -> Gear.spear(level);
            case AXE -> Gear.axe(level);
            case BOW -> Gear.bow(level);
            default -> Gear.sword(level);
        };
        hold(z, weapon);
        z.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        z.setDropChance(EquipmentSlot.OFFHAND, 0.0F);
        level.addFreshEntity(z);
        return z;
    }

    private static void set(Zombie z, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, double v) {
        var instance = z.getAttribute(a);
        if (instance != null) instance.setBaseValue(v);
    }

    private static void hold(Zombie z, ItemStack stack) {
        z.setItemSlot(EquipmentSlot.MAINHAND, stack);
        z.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    UUID id() { return z.getUUID(); }
    boolean isGone() { return z.isRemoved() || !z.isAlive(); }
    void cleanup() { if (cart != null) cart.discard(); }
    void remove() { cleanup(); z.discard(); }

    void tick() {
        ServerLevel level = (ServerLevel) z.level();
        age++;
        if (attackCd > 0) attackCd--;
        if (moveCd > 0) moveCd--;
        if (healCd > 0) healCd--;
        tickCart(level);

        ServerPlayer target = nearest(level);
        if (target == null) {
            z.getNavigation().stop();
            return;
        }
        z.setTarget(target);
        z.lookAt(target, 360, 360);
        z.setYHeadRot(z.getYRot());
        z.setYBodyRot(z.getYRot());

        if (z.getHealth() < 14 && heals > 0 && healCd == 0) {
            heals--;
            healCd = 200;
            z.heal(8);
            z.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 0));
            level.playSound(null, z.getX(), z.getY(), z.getZ(), SoundEvents.PLAYER_BURP, SoundSource.HOSTILE, 1, 1);
        }
        if (age % 25 == 0 && z.getRandom().nextBoolean()) strafeDir = -strafeDir;

        double dist = z.distanceTo(target);
        switch (style) {
            case MACE -> mace(level, target, dist);
            case SPEARMACE -> spearMace(level, target, dist);
            case SWORD -> sword(level, target, dist);
            case AXE -> melee(level, target, dist, 22);
            case SPEAR -> spear(level, target, dist);
            case CART -> cartStyle(level, target, dist);
            case BOW -> bow(level, target, dist);
        }
    }

    private ServerPlayer nearest(ServerLevel level) {
        ServerPlayer best = null;
        double bestDist = 64 * 64;
        for (ServerPlayer p : level.players()) {
            double d = p.distanceToSqr(z);
            if (p.isAlive() && !p.isCreative() && !p.isSpectator() && d < bestDist) {
                best = p;
                bestDist = d;
            }
        }
        return best;
    }

    // ---------- movement helpers ----------

    private Vec3 toward(Entity t) {
        Vec3 d = t.position().subtract(z.position());
        return new Vec3(d.x, 0, d.z).normalize();
    }

    private void velocity(double x, double y, double zz) {
        z.setDeltaMovement(x, y, zz);
        z.syncVelocity = true;
    }

    private void chase(ServerPlayer t) {
        z.getNavigation().moveTo(t, 1.25);
    }

    private void strafe(ServerPlayer t, double forward) {
        if (!z.onGround()) return;
        z.getNavigation().stop();
        Vec3 f = toward(t);
        Vec3 side = new Vec3(-f.z, 0, f.x).scale(strafeDir * 0.18);
        Vec3 v = side.add(f.scale(forward));
        velocity(v.x, z.getDeltaMovement().y, v.z);
    }

    private boolean hit(ServerLevel level, ServerPlayer t, double reach, int cooldown) {
        if (attackCd > 0 || z.distanceTo(t) > reach || !z.hasLineOfSight(t)) return false;
        attackCd = cooldown;
        z.swingForAttack(InteractionHand.MAIN_HAND);
        return z.doHurtTarget(level, t);
    }

    private void windJump(ServerLevel level, ServerPlayer t, double power) {
        Vec3 f = toward(t).scale(Math.min(0.6, z.distanceTo(t) * 0.07));
        velocity(f.x, power, f.z);
        z.getNavigation().stop();
        airborne = true;
        level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, z.getX(), z.getY(), z.getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, z.getX(), z.getY(), z.getZ(), SoundEvents.WIND_CHARGE_BURST, SoundSource.HOSTILE, 1, 1);
    }

    private void throwCharge(ServerLevel level, ServerPlayer t) {
        var charge = EntityTypes.WIND_CHARGE.create(level, EntitySpawnReason.COMMAND);
        if (charge == null) return;
        Vec3 dir = t.getEyePosition().subtract(z.getEyePosition()).normalize();
        Vec3 from = z.getEyePosition().add(dir);
        charge.setOwner(z);
        charge.setPos(from.x, from.y, from.z);
        charge.setDeltaMovement(dir.scale(1.4));
        level.addFreshEntity(charge);
        z.swingForAttack(InteractionHand.OFF_HAND);
    }

    // ---------- styles ----------

    /** Steer while falling, then smash. A hit bounces straight back up for a chain. */
    private void steerAndSmash(ServerLevel level, ServerPlayer t) {
        Vec3 d = t.position().subtract(z.position());
        Vec3 h = new Vec3(d.x, 0, d.z);
        Vec3 v = h.length() > 0.7 ? h.normalize().scale(0.45) : h.scale(0.5);
        velocity(v.x, z.getDeltaMovement().y, v.z);
        if (z.getDeltaMovement().y < 0 && z.fallDistance > 1.5 && hit(level, t, 3.3, 12)) {
            z.resetFallDistance();
            if (z.getRandom().nextFloat() < 0.6F) windJump(level, t, 1.1);
        }
    }

    private void mace(ServerLevel level, ServerPlayer t, double dist) {
        if (airborne) {
            if (z.onGround() && z.getDeltaMovement().y <= 0) airborne = false;
            else { steerAndSmash(level, t); return; }
        }
        if (moveCd == 0 && z.onGround() && dist < 14) {
            moveCd = 60;
            windJump(level, t, 1.25);
            return;
        }
        if (dist > 10 && age % 40 == 0) throwCharge(level, t);
        melee(level, t, dist, 20);
    }

    /** Lunge in with the spear to close distance, then launch and swap to the mace. */
    private void spearMace(ServerLevel level, ServerPlayer t, double dist) {
        if (airborne) {
            hold(z, Gear.mace(level));
            if (z.onGround() && z.getDeltaMovement().y <= 0) airborne = false;
            else { steerAndSmash(level, t); return; }
        }
        if (dist > 7) {
            hold(z, Gear.spear(level));
            lunge(t);
            chase(t);
        } else if (moveCd == 0 && z.onGround()) {
            moveCd = 55;
            hold(z, Gear.spear(level));
            hit(level, t, 4.5, 5);
            windJump(level, t, 1.2);
        } else {
            melee(level, t, dist, 14);
        }
    }

    private void lunge(ServerPlayer t) {
        if (moveCd > 0 || !z.onGround()) return;
        moveCd = 30;
        Vec3 f = toward(t).scale(1.3);
        velocity(f.x, 0.3, f.z);
    }

    private void spear(ServerLevel level, ServerPlayer t, double dist) {
        if (dist > 6) {
            lunge(t);
            chase(t);
        } else {
            // Keep the player at the tip: back off if close, step in if far.
            strafe(t, dist < 3 ? -0.25 : dist > 4 ? 0.22 : 0);
        }
        hit(level, t, 4.5, 18);
    }

    /** Spacing, strafing, jump crits and backing off between swings. */
    private void melee(ServerLevel level, ServerPlayer t, double dist, int cooldown) {
        if (dist > 4) {
            chase(t);
            return;
        }
        strafe(t, attackCd > cooldown / 2 || dist < 2 ? -0.15 : 0.22);
        if (attackCd == 6 && z.onGround() && z.getRandom().nextBoolean()) {
            Vec3 v = z.getDeltaMovement();
            velocity(v.x, 0.42, v.z);
        }
        boolean falling = !z.onGround() && z.getDeltaMovement().y < 0;
        // Raise damage before the hit: a second damage call would be eaten by hurt immunity.
        set(z, Attributes.ATTACK_DAMAGE, falling ? 4 : 1);
        if (hit(level, t, 3.1, cooldown) && falling) {
            level.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 15, 0.3, 0.5, 0.3, 0.2);
        }
        set(z, Attributes.ATTACK_DAMAGE, 1);
    }

    private void sword(ServerLevel level, ServerPlayer t, double dist) {
        // Swap to the axe to break a raised shield.
        boolean blocking = t.isBlocking();
        if (z.getMainHandItem().is(Items.DIAMOND_AXE) != blocking) {
            hold(z, blocking ? Gear.axe(level) : Gear.sword(level));
        }
        melee(level, t, dist, 13);
    }

    private void cartStyle(ServerLevel level, ServerPlayer t, double dist) {
        if (cart == null && moveCd == 0 && dist < 8 && z.hasLineOfSight(t)) {
            var tnt = EntityTypes.TNT_MINECART.create(level, EntitySpawnReason.COMMAND);
            if (tnt != null) {
                tnt.setPos(t.getX(), t.getY(), t.getZ());
                level.addFreshEntity(tnt);
                cart = tnt;
                cartFuse = 16; // time to hit the cart away or run
                moveCd = 80;
                shoot(level, t, Gear.bow(level), 1.6);
            }
        }
        if (cart != null) {
            strafe(t, -0.3);
            return;
        }
        hold(z, Gear.sword(level));
        melee(level, t, dist, 14);
    }

    private void tickCart(ServerLevel level) {
        if (cart == null) return;
        if (cart.isRemoved()) { cart = null; return; }
        if (--cartFuse <= 0) {
            Vec3 p = cart.position();
            cart.discard();
            cart = null;
            level.explode(z, p.x, p.y + 0.3, p.z, 3.5F, Level.ExplosionInteraction.NONE);
        }
    }

    private void shoot(ServerLevel level, ServerPlayer t, ItemStack bow, double speed) {
        hold(z, bow);
        var arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.COMMAND);
        if (arrow == null) return;
        Vec3 from = z.getEyePosition();
        double ticks = from.distanceTo(t.getEyePosition()) / speed;
        // Lead the target and allow for arrow drop.
        Vec3 aim = t.position().add(0, 1.0, 0)
                .add(t.getKnownMovement().multiply(ticks, 0, ticks))
                .add(0, 0.025 * ticks * ticks, 0);
        arrow.setOwner(z);
        arrow.setPos(from.x, from.y - 0.1, from.z);
        arrow.setDeltaMovement(aim.subtract(from).normalize().scale(speed));
        arrow.setBaseDamage(3.5);
        arrow.igniteForSeconds(100);
        level.addFreshEntity(arrow);
        z.swingForAttack(InteractionHand.MAIN_HAND);
        level.playSound(null, z.getX(), z.getY(), z.getZ(), SoundEvents.ARROW_SHOOT, SoundSource.HOSTILE, 1, 1);
    }

    private void bow(ServerLevel level, ServerPlayer t, double dist) {
        if (dist < 4) {
            hold(z, Gear.sword(level));
            melee(level, t, dist, 14);
            return;
        }
        if (dist > 24) chase(t);
        else strafe(t, dist < 10 ? -0.22 : 0);
        if (attackCd == 0 && z.hasLineOfSight(t)) {
            attackCd = 22;
            shoot(level, t, Gear.bow(level), 2.6);
        }
    }
}
