package com.luxof.lapisworks.interop.hierophantics.blocks;

import at.petrak.hexcasting.api.block.HexBlockEntity;
import com.luxof.lapisworks.interop.hierophantics.Chariot;
import com.luxof.lapisworks.interop.hierophantics.data.AmalgamationIota;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;
import java.util.UUID;

public final class ChariotMindEntity extends HexBlockEntity {
    private UUID originId = UUID.randomUUID();
    private AmalgamationIota.Data configured;

    public ChariotMindEntity(BlockPos pos, BlockState state) {
        super(Chariot.MIND_ENTITY.get(), pos, state);
    }

    public AmalgamationIota.Data data() {
        if (configured == null) {
            return new AmalgamationIota.Data(GlobalPos.of(getLevel().dimension(), getBlockPos()), originId,
                    getBlockState().getValue(ChariotMind.LESSER), 0, 0, List.of());
        }
        return configured;
    }

    public void update(AmalgamationIota.Data next) {
        configured = next;
        sync();
    }

    @Override
    protected void saveModData(ValueOutput output) {
        output.store("origin_id", UUIDUtil.CODEC, originId);
        if (configured != null) output.store("amalgam", AmalgamationIota.DATA.codec(), configured);
    }

    @Override
    protected void loadModData(ValueInput input) {
        originId = input.read("origin_id", UUIDUtil.CODEC).orElse(originId);
        configured = input.read("amalgam", AmalgamationIota.DATA.codec()).orElse(null);
    }
}
