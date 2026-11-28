package com.luxof.lapisworks.ritual;

import at.petrak.hexcasting.api.HexAPI;
import at.petrak.hexcasting.api.casting.ParticleSpray;
import at.petrak.hexcasting.api.casting.eval.vm.CastingImage;
import at.petrak.hexcasting.api.casting.eval.vm.CastingVM;
import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.api.casting.iota.IotaType;
import at.petrak.hexcasting.api.casting.iota.PatternIota;
import at.petrak.hexcasting.api.pigment.FrozenPigment;
import at.petrak.hexcasting.common.lib.HexItems;
import com.luxof.lapisworks.blocks.ChalkBlock;
import com.luxof.lapisworks.blocks.ChalkWithPatternEntity;
import com.luxof.lapisworks.blocks.Ritus;
import com.luxof.lapisworks.blocks.RitusEntity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

public final class ChalkRituals extends SavedData {
    private static final Codec<ChalkRituals> CODEC = RecordCodecBuilder.create(fields -> fields.group(
        Run.CODEC.listOf().fieldOf("rituals").forGetter(data -> data.runs),
        Codec.BOOL.optionalFieldOf("original_manager_imported", false).forGetter(data -> data.originalManagerImported)
    ).apply(fields, ChalkRituals::new));
    private static final SavedDataType<ChalkRituals> TYPE = new SavedDataType<>(
        Identifier.parse("lapisworks:one_time_rituals"), () -> new ChalkRituals(List.of(), false), CODEC);
    private static final TagKey<Block> BURN_EXEMPT = TagKey.create(Registries.BLOCK,
        Identifier.parse("lapisworks:onetimeritual_burn_blacklist"));

    private final List<Run> runs;
    private boolean originalManagerImported;

    private ChalkRituals(List<Run> runs, boolean originalManagerImported) {
        this.runs = new ArrayList<>(runs);
        this.originalManagerImported = originalManagerImported;
    }

    public static void importOriginalManagers(ServerStartedEvent event) {
        for (var world : event.getServer().getAllLevels()) {
            var storage = world.getDataStorage();
            var existing = storage.get(TYPE);
            if (existing != null && existing.originalManagerImported) continue;
            var original = OriginalRitualManager.read(world);
            if (original == null) continue;
            var rituals = storage.computeIfAbsent(TYPE);
            int conflicts = 0;
            for (var run : original.getRuns()) {
                if (rituals.occupied(run.pos, null) || run.trail.stream().anyMatch(pos -> rituals.occupied(pos, null))) {
                    conflicts++;
                } else {
                    rituals.runs.add(run);
                }
            }
            rituals.originalManagerImported = true;
            rituals.setDirty();
            OriginalRitualManager.log(world, original, conflicts);
        }
    }

    public static InteractionResult start(Level level, BlockPos pos, BlockState state, Player player, ItemStack stack) {
        if (stack.is(HexItems.BATTERY.get())) return InteractionResult.TRY_WITH_EMPTY_HAND;
        var holder = HexAPI.instance().findMediaHolder(stack);
        if (holder == null || holder.getMedia() <= 0) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (!(level instanceof ServerLevel world) || !(player instanceof ServerPlayer owner)) {
            return InteractionResult.SUCCESS;
        }
        var rituals = world.getDataStorage().computeIfAbsent(TYPE);
        if (rituals.occupied(pos, null)) return InteractionResult.FAIL;
        long media = holder.withdrawMedia(-1, player.hasInfiniteMaterials());
        if (media <= 0) return InteractionResult.FAIL;
        Direction attached = state.getValue(ChalkBlock.ATTACHED);
        rituals.runs.add(new Run(pos.immutable(), initialDirection(owner.getLookAngle(), attached), null,
            owner.getUUID(), true, media, new CastingImage(), HexAPI.instance().getPigment(owner), null, null, List.of()));
        rituals.setDirty();
        return InteractionResult.SUCCESS;
    }

    public static boolean startReusable(ServerLevel world, RitusEntity host, ServerPlayer player) {
        var pos = host.getBlockPos();
        var rituals = world.getDataStorage().computeIfAbsent(TYPE);
        if (rituals.occupied(pos, null) || rituals.runs.stream().anyMatch(run -> pos.equals(run.ritus))) return false;
        var attached = host.getBlockState().getValue(ChalkBlock.ATTACHED);
        var run = new Run(pos, initialDirection(player.getLookAngle(), attached), null, player.getUUID(), true, 0,
            new CastingImage(), HexAPI.instance().getPigment(player), host.getTuning(), pos, List.of());
        rituals.runs.add(run);
        rituals.setDirty();
        return true;
    }

    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world)) return;
        var rituals = world.getDataStorage().get(TYPE);
        if (rituals == null || rituals.runs.isEmpty()) return;
        for (var run : List.copyOf(rituals.runs)) {
            if (!loaded(world, run.pos)) continue;
            if (run.ritus != null && (world.getGameTime() % 2 != 0 || !loaded(world, run.ritus))) continue;
            if (!rituals.step(world, run)) rituals.runs.remove(run);
            rituals.setDirty();
        }
    }

    private boolean step(ServerLevel world, Run run) {
        var state = world.getBlockState(run.pos);
        var owner = run.owner(world);
        if (!participates(state) || run.ritus != null && run.host(world) == null
            || owner != null && !world.mayInteract(owner, run.pos)) {
            finish(world, run, owner);
            return false;
        }
        var next = next(world, run, state.getValue(ChalkBlock.ATTACHED));
        var env = new ChalkRitualEnv(world, run);
        setPowered(world, run.pos, state, true);
        run.trail.add(run.pos);
        if (world.getBlockEntity(run.pos) instanceof ChalkWithPatternEntity glyphs && !glyphs.getPatterns().isEmpty()) {
            var vm = new CastingVM(run.image, env);
            var result = vm.queueExecuteAndWrapIotas(glyphs.getPatterns().stream().map(PatternIota::new).toList(), world);
            if (!result.getResolutionType().getSuccess()) {
                finish(world, run, owner);
                return false;
            }
            run.image = vm.getImage().removeTransientComponents();
        }
        if (next == null) {
            finish(world, run, owner);
            return false;
        }
        var normal = state.getValue(ChalkBlock.ATTACHED).getOpposite().getUnitVec3i();
        ParticleSpray.burst(Vec3.atCenterOf(run.pos).add(Vec3.atLowerCornerOf(normal).scale(0.45)), 0.45, 5)
            .sprayParticles(world, run.pigment);
        int trailLength = run.ritus == null ? 1 : 5;
        while (run.trail.size() > trailLength) retireStroke(world, run.trail.removeFirst(), owner, run.ritus == null);
        run.previous = run.pos;
        run.pos = run.pos.relative(next);
        run.forward = next;
        return true;
    }

    private static void finish(ServerLevel world, Run run, @Nullable ServerPlayer owner) {
        for (var pos : run.trail) retireStroke(world, pos, owner, run.ritus == null);
        run.trail.clear();
    }

    private @Nullable Direction next(ServerLevel world, Run run, Direction attached) {
        if (canContinue(world, run, run.forward, attached)) return run.forward;
        var choices = new ArrayList<Direction>();
        for (var direction : Direction.values()) {
            if (direction != run.forward.getOpposite() && canContinue(world, run, direction, attached)) choices.add(direction);
        }
        return choices.isEmpty() ? null : choices.get(world.getRandom().nextInt(choices.size()));
    }

    private boolean canContinue(ServerLevel world, Run run, Direction direction, Direction attached) {
        if (direction.getAxis() == attached.getAxis()) return false;
        var pos = run.pos.relative(direction);
        if (occupied(pos, run) || !loaded(world, pos)) return false;
        var neighbor = world.getBlockState(pos);
        return participates(neighbor) && neighbor.getValue(ChalkBlock.ATTACHED) == attached
            && !neighbor.getValue(ChalkBlock.POWERED);
    }

    private boolean occupied(BlockPos pos, @Nullable Run own) {
        return runs.stream().anyMatch(other -> other != own && (other.pos.equals(pos) || other.trail.contains(pos)));
    }

    private static Direction initialDirection(Vec3 look, Direction attached) {
        Direction best = Direction.NORTH;
        double score = -Double.MAX_VALUE;
        for (var direction : Direction.values()) {
            if (direction.getAxis() == attached.getAxis()) continue;
            double projection = look.dot(Vec3.atLowerCornerOf(direction.getUnitVec3i()));
            if (projection > score) {
                score = projection;
                best = direction;
            }
        }
        return best;
    }

    private static boolean loaded(ServerLevel world, BlockPos pos) {
        return world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    private static boolean participates(BlockState state) {
        return state.getBlock() instanceof ChalkBlock || state.getBlock() instanceof Ritus;
    }

    private static void retireStroke(ServerLevel world, BlockPos pos, @Nullable ServerPlayer owner, boolean burn) {
        if (!loaded(world, pos)) return;
        var state = world.getBlockState(pos);
        if (!participates(state)) return;
        if (burn && !state.is(BURN_EXEMPT) && (owner == null || world.mayInteract(owner, pos))) world.removeBlock(pos, false);
        else setPowered(world, pos, state, false);
    }

    private static void setPowered(ServerLevel world, BlockPos pos, BlockState state, boolean powered) {
        if (state.getValue(ChalkBlock.POWERED) != powered)
            world.setBlock(pos, state.setValue(ChalkBlock.POWERED, powered), Block.UPDATE_CLIENTS);
    }

    static final class Run {
        static final Codec<Run> CODEC = RecordCodecBuilder.create(fields -> fields.group(
            BlockPos.CODEC.fieldOf("position").forGetter(run -> run.pos),
            Direction.CODEC.fieldOf("direction").forGetter(run -> run.forward),
            BlockPos.CODEC.optionalFieldOf("previous").forGetter(run -> Optional.ofNullable(run.previous)),
            UUIDUtil.CODEC.fieldOf("owner").forGetter(run -> run.ownerId),
            Codec.BOOL.fieldOf("caster_enabled").forGetter(run -> run.casterEnabled),
            Codec.LONG.fieldOf("media").forGetter(run -> run.media),
            CastingImage.getCODEC().fieldOf("image").forGetter(run -> run.image),
            FrozenPigment.CODEC.fieldOf("pigment").forGetter(run -> run.pigment),
            IotaType.TYPED_CODEC.optionalFieldOf("frequency").forGetter(run -> Optional.ofNullable(run.frequency)),
            BlockPos.CODEC.optionalFieldOf("ritus").forGetter(run -> Optional.ofNullable(run.ritus)),
            BlockPos.CODEC.listOf().optionalFieldOf("trail", List.of()).forGetter(run -> run.trail)
        ).apply(fields, (pos, forward, previous, owner, enabled, media, image, pigment, frequency, ritus, trail) ->
            new Run(pos, forward, previous.orElse(null), owner, enabled, media, image, pigment,
                frequency.orElse(null), ritus.orElse(null), trail)));

        BlockPos pos;
        Direction forward;
        @Nullable BlockPos previous;
        final UUID ownerId;
        boolean casterEnabled;
        long media;
        CastingImage image;
        FrozenPigment pigment;
        @Nullable Iota frequency;
        final @Nullable BlockPos ritus;
        final List<BlockPos> trail;

        Run(BlockPos pos, Direction forward, @Nullable BlockPos previous, UUID ownerId, boolean casterEnabled, long media,
            CastingImage image, FrozenPigment pigment, @Nullable Iota frequency, @Nullable BlockPos ritus, List<BlockPos> trail) {
            this.pos = pos;
            this.forward = forward;
            this.previous = previous;
            this.ownerId = ownerId;
            this.casterEnabled = casterEnabled;
            this.media = Math.max(0, media);
            this.image = image;
            this.pigment = pigment;
            this.frequency = frequency;
            this.ritus = ritus;
            this.trail = new ArrayList<>(trail);
            // The first one-time save format retained a single trailing stroke.
            if (trail.isEmpty() && previous != null) this.trail.add(previous);

        }

        @Nullable RitusEntity host(ServerLevel world) {
            return ritus != null && loaded(world, ritus) && world.getBlockEntity(ritus) instanceof RitusEntity tile ? tile : null;
        }

        @Nullable ServerPlayer owner(ServerLevel world) {
            return world.getEntity(ownerId) instanceof ServerPlayer player ? player : null;
        }
    }
}
