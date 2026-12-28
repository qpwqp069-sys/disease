package com.diseasemod;

import io.netty.buffer.ByteBuf;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Сервер -> клиент: список болезней игрока, таймеры, флаг паники и состояние сахара/лекарств для интерфейса.
 * ticksToNext = -1 означает, что новых болезней уже не будет (получены все).
 */
public record DiseaseSyncPayload(
        List<String> ids,
        int ticksToNext,
        int ticksToReset,
        boolean panicking,
        int bloodSugar,
        int sugarTrend,
        int bandageTicks,
        int sedativeTicks,
        int allergyGuardTicks,
        int inhalerTicks,
        int splintTicks,
        int elixirTicks,
        int memoryTicks,
        int feverCoolTicks,
        int remissionTicks
) implements CustomPacketPayload {
    public DiseaseSyncPayload {
        ids = ids == null ? List.of() : List.copyOf(ids);
    }

    public static final Identifier PAYLOAD_ID = Identifier.fromNamespaceAndPath(Diseases.MOD_ID, "sync");
    public static final CustomPacketPayload.Type<DiseaseSyncPayload> ID = new CustomPacketPayload.Type<>(PAYLOAD_ID);
    private static final StreamCodec<ByteBuf, List<String>> IDS_CODEC =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, DiseaseSyncPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                IDS_CODEC.encode(buf, payload.ids());
                buf.writeInt(payload.ticksToNext());
                buf.writeInt(payload.ticksToReset());
                buf.writeBoolean(payload.panicking());
                buf.writeVarInt(payload.bloodSugar());
                buf.writeInt(payload.sugarTrend());
                buf.writeVarInt(payload.bandageTicks());
                buf.writeVarInt(payload.sedativeTicks());
                buf.writeVarInt(payload.allergyGuardTicks());
                buf.writeVarInt(payload.inhalerTicks());
                buf.writeVarInt(payload.splintTicks());
                buf.writeVarInt(payload.elixirTicks());
                buf.writeVarInt(payload.memoryTicks());
                buf.writeVarInt(payload.feverCoolTicks());
                buf.writeVarInt(payload.remissionTicks());
            },
            buf -> new DiseaseSyncPayload(
                    IDS_CODEC.decode(buf),
                    buf.readInt(),
                    buf.readInt(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
