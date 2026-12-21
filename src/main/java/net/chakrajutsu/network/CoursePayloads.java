package net.chakrajutsu.network;

import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.chakrajutsu.ChakraJutsuMod;

/** Сообщения трассы (CourseRuns на сервере, CourseHud и CourseScreen на клиенте). */
public final class CoursePayloads {
    /**
     * Сервер → клиент: бег по трассе. state — ARMED (стоит в воротах старта), STARTED, CHECKPOINT, FINISH, CANCEL; ticks — сколько уже бежит
     * (на финише — итог); passed и total — отметки; best — лучшее время игрока (−1 — нет), record — это рекорд.
     */
    public record Run(int state, int ticks, int passed, int total, int best, boolean record, String name) implements CustomPacketPayload {
        public static final int ARMED = 0, STARTED = 1, CHECKPOINT = 2, FINISH = 3, CANCEL = 4;
        public static final Type<Run> TYPE = new Type<>(ChakraJutsuMod.id("course_run"));
        public static final StreamCodec<ByteBuf, Run> STREAM_CODEC = StreamCodec.of((buf, r) -> {
            ByteBufCodecs.VAR_INT.encode(buf, r.state);
            ByteBufCodecs.VAR_INT.encode(buf, r.ticks);
            ByteBufCodecs.VAR_INT.encode(buf, r.passed);
            ByteBufCodecs.VAR_INT.encode(buf, r.total);
            ByteBufCodecs.INT.encode(buf, r.best);
            ByteBufCodecs.BOOL.encode(buf, r.record);
            ByteBufCodecs.STRING_UTF8.encode(buf, r.name);
        }, buf -> new Run(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.INT.decode(buf), ByteBufCodecs.BOOL.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Сервер → клиент: открыть окно ворот. kind — CourseBlock.Kind; rows — рекорды «имя\tтики» по порядку; best — свой (−1 — нет);
     * editable — можно менять размер (творческий).
     */
    public record Info(BlockPos pos, int kind, int width, int height, String name, boolean editable, List<String> rows, int best) implements CustomPacketPayload {
        public static final Type<Info> TYPE = new Type<>(ChakraJutsuMod.id("course_info"));
        private static final StreamCodec<ByteBuf, List<String>> ROWS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(32));
        public static final StreamCodec<ByteBuf, Info> STREAM_CODEC = StreamCodec.of((buf, i) -> {
            BlockPos.STREAM_CODEC.encode(buf, i.pos);
            ByteBufCodecs.VAR_INT.encode(buf, i.kind);
            ByteBufCodecs.VAR_INT.encode(buf, i.width);
            ByteBufCodecs.VAR_INT.encode(buf, i.height);
            ByteBufCodecs.STRING_UTF8.encode(buf, i.name);
            ByteBufCodecs.BOOL.encode(buf, i.editable);
            ROWS.encode(buf, i.rows);
            ByteBufCodecs.INT.encode(buf, i.best);
        }, buf -> new Info(BlockPos.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.BOOL.decode(buf), ROWS.decode(buf), ByteBufCodecs.INT.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Клиент → сервер: новый размер ворот и (у старта) имя трассы. */
    public record Edit(BlockPos pos, int width, int height, String name) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(ChakraJutsuMod.id("course_edit"));
        public static final StreamCodec<ByteBuf, Edit> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Edit::pos, ByteBufCodecs.VAR_INT, Edit::width, ByteBufCodecs.VAR_INT, Edit::height, ByteBufCodecs.stringUtf8(32), Edit::name, Edit::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Клиент → сервер: сорвался — заново (к последней отметке или на старт). */
    public record Retry() implements CustomPacketPayload {
        public static final Retry INSTANCE = new Retry();
        public static final Type<Retry> TYPE = new Type<>(ChakraJutsuMod.id("course_retry"));
        public static final StreamCodec<ByteBuf, Retry> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private CoursePayloads() {}
}
