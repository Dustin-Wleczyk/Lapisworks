package com.luxof.lapisworks.items;

import com.luxof.lapisworks.Lapisworks;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.EffectParticleModificationEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

public final class CollarEffects {
    private CollarEffects() {}

    public static boolean hasStealth(LivingEntity wearer) {
        return hasAddition(wearer, Collar.STEALTH);
    }

    public static void hideInvisibilityParticles(EffectParticleModificationEvent event) {
        if (event.getEffect().is(MobEffects.INVISIBILITY) && hasStealth(event.getEntity())) {
            event.setVisible(false);
        }
    }

    public static void ringBell(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer wearer) || !wearer.isAlive() || wearer.isSpectator()) return;
        var motion = wearer.getKnownMovement();
        double speed = Math.hypot(motion.x, motion.z);
        if (speed < 0.1 || !hasAddition(wearer, Collar.BELL)) return;
        var random = wearer.getRandom();
        if (random.nextDouble() < 0.25 || wearer.tickCount % 20 > random.nextInt(11)) return;
        float pitch = 0.8f + (float) (speed - 0.1) * 0.5f + random.nextFloat() * 0.1f;
        wearer.level().playSound(null, wearer.getX(), wearer.getY(), wearer.getZ(),
                Lapisworks.COLLAR_BELL_SOUND.get(), SoundSource.AMBIENT, 0.4f, pitch);
    }

    private static boolean hasAddition(LivingEntity wearer, Identifier addition) {
        return WornNecklaces.find(wearer,
                stack -> stack.is(Lapisworks.COLLAR.get()) && Collar.additions(stack).contains(addition)) != null;
    }
}
