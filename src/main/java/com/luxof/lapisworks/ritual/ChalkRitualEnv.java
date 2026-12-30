package com.luxof.lapisworks.ritual;

import at.petrak.hexcasting.api.HexAPI;
import at.petrak.hexcasting.api.casting.ParticleSpray;
import at.petrak.hexcasting.api.casting.eval.CastResult;
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment;
import at.petrak.hexcasting.api.casting.eval.MishapEnvironment;
import at.petrak.hexcasting.api.casting.eval.sideeffects.OperatorSideEffect;
import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.api.misc.MediaConstants;
import at.petrak.hexcasting.api.pigment.FrozenPigment;
import at.petrak.hexcasting.common.lib.HexAttributes;
import com.luxof.lapisworks.Lapisworks;
import com.luxof.lapisworks.EnchantedSentinels;
import com.luxof.lapisworks.blocks.TuneableAmethystEntity;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class ChalkRitualEnv extends CastingEnvironment {
    private final ChalkRituals.Run run;

    ChalkRitualEnv(ServerLevel world, ChalkRituals.Run run) {
        super(world);
        this.run = run;
    }

    public void setCasterEnabled(boolean enabled) {
        run.casterEnabled = enabled;
    }

    public boolean isSingleUse() {
        return run.ritus == null;
    }

    public @Nullable Iota frequency() {
        if (isSingleUse()) return run.frequency;
        var host = run.host(world);
        return host == null ? null : host.getTuning();
    }

    public void tune(@Nullable Iota frequency) {
        run.frequency = frequency;
    }

    @Override public @Nullable ServerPlayer getCastingEntity() {
        return run.casterEnabled ? run.owner(world) : null;
    }

    @Override protected long extractMediaEnvironment(long cost, boolean simulate) {
        if (!isSingleUse()) {
            var host = run.host(world);
            return host == null ? cost : cost - host.withdraw(cost, simulate);
        }
        var taken = Math.min(run.media, cost);
        if (!simulate) run.media -= taken;
        return cost - taken;
    }

    @Override protected boolean isVecInRangeEnvironment(Vec3 vec) {
        var caster = getCastingEntity();
        if (isSingleUse() && caster != null) {
            double radius = caster.getAttributeValue(HexAttributes.AMBIT_RADIUS) * 0.5;
            if (vec.distanceToSqr(caster.position()) <= radius * radius) return true;
            var sentinel = HexAPI.instance().getSentinel(caster);
            double sentinelRadius = caster.getAttributeValue(HexAttributes.SENTINEL_RADIUS) * 0.5;
            if (sentinel != null && sentinel.extendsRange() && sentinel.dimension().equals(world.dimension())
                && vec.distanceToSqr(sentinel.position()) <= sentinelRadius * sentinelRadius) return true;
            var enchanted = EnchantedSentinels.INSTANCE.get(caster);
            if (enchanted != null && enchanted.getDimension().equals(world.dimension())) {
                double enchantedRadius = enchanted.getRadius() * 0.5;
                if (vec.distanceToSqr(enchanted.getCenter()) <= enchantedRadius * enchantedRadius) return true;
            }
        }
        var frequency = frequency();
        if (frequency == null) return false;
        return world.getPoiManager().getInRange(holder -> holder.value() == Lapisworks.TUNEABLE_POI.get(),
                BlockPos.containing(vec), 17, PoiManager.Occupancy.ANY)
            .anyMatch(record -> {
                var pos = record.getPos();
                if (world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null
                    || !(world.getBlockEntity(pos) instanceof TuneableAmethystEntity amethyst)) return false;
                var tuned = amethyst.getTuning();
                double radiusSquared = Math.max(4.0, (double) amethyst.getMedia() / MediaConstants.DUST_UNIT);
                return tuned != null && Iota.tolerates(frequency, tuned)
                    && vec.distanceToSqr(Vec3.atCenterOf(pos)) <= radiusSquared;
            });
    }

    @Override protected boolean hasEditPermissionsAtEnvironment(BlockPos pos) {
        var owner = run.owner(world);
        return owner == null || owner.mayBuild() && world.mayInteract(owner, pos);
    }

    @Override public Vec3 mishapSprayPos() { return Vec3.atCenterOf(run.pos); }
    @Override public InteractionHand getCastingHand() { return InteractionHand.MAIN_HAND; }

    @Override public List<ItemStack> getUsableStacks(StackDiscoveryMode mode) {
        var caster = getCastingEntity();
        return caster == null ? List.of() : getUsableStacksForPlayer(mode, null, caster);
    }

    @Override public List<HeldItemInfo> getPrimaryStacks() {
        var caster = getCastingEntity();
        return caster == null ? List.of() : getPrimaryStacksForPlayer(InteractionHand.OFF_HAND, caster);
    }

    @Override public boolean replaceItem(Predicate<ItemStack> predicate, ItemStack stack, @Nullable InteractionHand hand) {
        var caster = getCastingEntity();
        return caster != null && replaceItemForPlayer(predicate, stack, hand, caster);
    }

    @Override public FrozenPigment getPigment() { return run.pigment; }

    @Override public FrozenPigment setPigment(FrozenPigment pigment) {
        var previous = run.pigment;
        run.pigment = pigment;
        return previous;
    }

    @Override public void produceParticles(ParticleSpray spray, FrozenPigment pigment) {
        spray.sprayParticles(world, pigment);
    }

    @Override public void printMessage(Component message) {
        var host = run.host(world);
        if (host != null) {
            host.postMessage(message, false);
        } else {
            var owner = run.owner(world);
            if (owner != null) owner.sendSystemMessage(message);
        }
    }

    @Override public void postExecution(CastResult result) {
        super.postExecution(result);
        for (var effect : result.getSideEffects()) {
            if (effect instanceof OperatorSideEffect.DoMishap mishap) {
                var message = mishap.getMishap().errorMessageWithName(this, mishap.getErrorCtx());
                if (message != null) {
                    var host = run.host(world);
                    if (host == null) printMessage(message);
                    else host.postMessage(message, true);
                }
            }
        }
    }

    @Override public MishapEnvironment getMishapEnvironment() {
        return new MishapEnvironment(world, null) {
            @Override public void yeetHeldItemsTowards(Vec3 targetPos) {}
            @Override public void dropHeldItems() {}
            @Override public void drown() {}
            @Override public void damage(float proportion) {}
            @Override public void removeXp(int amount) {}
            @Override public void blind(int ticks) {}
            @Override public void nauseate(int ticks) {}
        };
    }
}
