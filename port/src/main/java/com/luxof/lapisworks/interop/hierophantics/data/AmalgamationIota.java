package com.luxof.lapisworks.interop.hierophantics.data;

import at.petrak.hexcasting.api.casting.eval.CastingEnvironment;
import at.petrak.hexcasting.api.casting.iota.Iota;
import at.petrak.hexcasting.api.casting.iota.IotaType;
import com.luxof.lapisworks.Lapisworks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class AmalgamationIota extends Iota {
    public record Data(GlobalPos origin, UUID originId, boolean lesser, int loudness, double range, List<Iota> program) {
        public Data {
            program = List.copyOf(program);
        }

        public double maximumRange() {
            return lesser ? Lapisworks.MAX_SIMPLE_AMALGAM_RANGE.get() : Lapisworks.MAX_COMPLEX_AMALGAM_RANGE.get();
        }

        public double error() {
            double error = lesser ? (range - 32) * Lapisworks.SIMPLE_AMALGAM_ERR_MULTIPLIER.get()
                    : range * Lapisworks.COMPLEX_AMALGAM_ERR_MULTIPLIER.get();
            return Mth.clamp(error, 0, 32);
        }
    }

    public static final MapCodec<Data> DATA = RecordCodecBuilder.mapCodec(instance -> instance.group(
            GlobalPos.CODEC.fieldOf("origin").forGetter(Data::origin),
            UUIDUtil.CODEC.fieldOf("origin_id").forGetter(Data::originId),
            Codec.BOOL.fieldOf("lesser").forGetter(Data::lesser),
            Codec.intRange(0, 3).fieldOf("loudness").forGetter(Data::loudness),
            Codec.doubleRange(0, Double.MAX_VALUE).fieldOf("range").forGetter(Data::range),
            IotaType.TYPED_CODEC.listOf().fieldOf("program").forGetter(Data::program)
    ).apply(instance, Data::new));

    private static final MapCodec<AmalgamationIota> CODEC = DATA.xmap(AmalgamationIota::new, AmalgamationIota::data);
    public static final IotaType<AmalgamationIota> TYPE = new IotaType<>() {
        @Override public MapCodec<AmalgamationIota> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, AmalgamationIota> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
        }
        @Override public int color() { return 0x7000ff; }
    };

    private final Data data;

    public AmalgamationIota(Data data) {
        super(() -> TYPE);
        this.data = data;
    }

    public Data data() { return data; }

    @Override
    public boolean isTruthy(CastingEnvironment env) {
        return true;
    }

    @Override
    protected boolean toleratesOther(Iota other) {
        return other instanceof AmalgamationIota snapshot && snapshot.data.lesser() == data.lesser()
                && snapshot.data.loudness() == data.loudness() && snapshot.data.range() == data.range();
    }

    @Override
    public int hashCode() {
        return Objects.hash(data.lesser(), data.loudness(), data.range());
    }

    @Override
    public Iterable<Iota> subIotas() { return data.program(); }

    @Override
    public Component display() {
        return Component.translatable("render.lapisworks.iota_descs.amalgamation.general",
                Component.translatable("render.lapisworks.iota_descs.amalgamation.notiflevel." + data.loudness()),
                Component.translatable("render.lapisworks.iota_descs.amalgamation." + (data.lesser() ? "lesser" : "greater")),
                data.range()).withColor(TYPE.color());
    }
}
