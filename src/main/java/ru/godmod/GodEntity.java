package ru.godmod;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

public class GodEntity extends PathfinderMob {
    public GodEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setCustomName(Component.literal("§6БОГ"));
        this.setCustomNameVisible(true);
        this.setNoAi(true);
        this.setPersistenceRequired();
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        // /kill and the void must still work, otherwise the god can never be removed
        return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurt(source, amount);
    }
}
