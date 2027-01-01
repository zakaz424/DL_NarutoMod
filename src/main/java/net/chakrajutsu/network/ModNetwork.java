package net.chakrajutsu.network;

import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.client.ClientState;
import net.chakrajutsu.jutsu.Jutsu;
import net.chakrajutsu.jutsu.JutsuServer;
import net.chakrajutsu.jutsu.Mobility;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Шина (MOD/GAME) определяется NeoForge автоматически по типу события.
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ModNetwork {
    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("13");
        registrar.playBidirectional(NaturePayload.TYPE, NaturePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.StanceServer.onNature(player, payload.value());
                else ClientState.nature = payload.value();
            });
        });
        registrar.playBidirectional(GenomePayload.TYPE, GenomePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.GenomeServer.onChoose(player, payload.preferred(), payload.active() - 1); // с клиента active — номер главного + 1
                else net.chakrajutsu.client.GenomeScreen.received(payload);
            });
        });
        registrar.playBidirectional(StancePayload.TYPE, StancePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.StanceServer.onStance(player, payload.seals());
                else ClientState.stance = payload.seals();
            });
        });
        registrar.playBidirectional(DrillPayload.TYPE, DrillPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.ControlDrill.toggle(player);
                else net.chakrajutsu.client.DrillLeaf.received(payload);
            });
        });
        registrar.playBidirectional(TreePayload.TYPE, TreePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.TreeTraining.received(player, payload);
                else net.chakrajutsu.client.TreeTrain.received(payload);
            });
        });
        registrar.playBidirectional(PaperPayload.TYPE, PaperPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.PaperTraining.received(player, payload);
                else net.chakrajutsu.client.PaperTrain.received(payload);
            });
        });
        registrar.playToClient(FusionPayload.TYPE, FusionPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> ClientState.fusion = payload.id());
        });
        registrar.playToClient(PointsPayload.TYPE, PointsPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> ClientState.points(payload));
        });
        registrar.playToClient(CoursePayloads.Run.TYPE, CoursePayloads.Run.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.CourseHud.onRun(payload));
        });
        registrar.playToClient(CoursePayloads.Info.TYPE, CoursePayloads.Info.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.CourseScreen.open(payload));
        });
        registrar.playToServer(PointChargePayload.TYPE, PointChargePayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                var st = player.getData(net.chakrajutsu.chakra.ModAttachments.CAST);
                int s = payload.seal();
                st.focusPoint = s >= 0 && s < net.chakrajutsu.jutsu.HandSeal.values().length && s != net.chakrajutsu.jutsu.HandSeal.MONKEY.ordinal()
                        && net.chakrajutsu.jutsu.StanceServer.stance(player).contains(net.chakrajutsu.jutsu.HandSeal.values()[s]) ? s : -1;
            }
        }));
        registrar.playToClient(SoloSealFxPayload.TYPE, SoloSealFxPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.SoloSeal.onFx(payload)));
        registrar.playToServer(SoloSealPayload.TYPE, SoloSealPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.SoloSeals.onRelease(player, payload.seal());
        }));
        registrar.playToServer(KunaiSkinPayload.TYPE, KunaiSkinPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.item.KunaiLook.set(player.getMainHandItem(), payload.skin());
        }));
        registrar.playToServer(CoursePayloads.Edit.TYPE, CoursePayloads.Edit.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.course.CourseRuns.edit(player, payload);
            });
        });
        registrar.playToServer(CoursePayloads.Retry.TYPE, CoursePayloads.Retry.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.course.CourseRuns.retry(player);
            });
        });
        registrar.playToServer(SealSequencePayload.TYPE, SealSequencePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) JutsuServer.onSeals(player, payload.toSeals(), payload.cross());
            });
        });
        registrar.playToServer(ChakraInfusePayload.TYPE, ChakraInfusePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) JutsuServer.onInfuse(player, payload.kind(), payload.pressed(), payload.forward(), payload.strafe());
            });
        });
        registrar.playToServer(MovementStatePayload.TYPE, MovementStatePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) JutsuServer.onMovementState(player, payload.flags());
            });
        });
        registrar.playToServer(MoveBoostPayload.TYPE, MoveBoostPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) Mobility.onBoost(player, payload.kind(), payload.used());
            });
        });
        registrar.playToServer(StrikePayload.TYPE, StrikePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.SpeedStrike.strike(player, payload.target(), payload.speed());
            });
        });
        registrar.playToServer(FlickerPayload.TYPE, FlickerPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) JutsuServer.onQuickFlicker(player, payload.forward(), payload.strafe(), payload.up());
            });
        });
        registrar.playToServer(CloneTossPayload.TYPE, CloneTossPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.ShadowClones.toss(player, payload.helper(), payload.air());
            });
        });
        registrar.playToServer(CloneOrderPayload.TYPE, CloneOrderPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.ShadowClones.command(player, payload);
            });
        });
        registrar.playToServer(DispelPayload.TYPE, DispelPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (payload.clones()) Mobility.dispelClones(player);
                else Mobility.dispel(player);
            });
        });
        registrar.playBidirectional(HandPosePayload.TYPE, HandPosePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) Mobility.onHandPose(player, payload.mode(), payload.seal());
                else ClientState.setPose(payload.entityId(), payload.mode(), payload.seal());
            });
        });
        registrar.playBidirectional(LandingPayload.TYPE, LandingPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) Mobility.onLanding(player, payload.fall());
                else net.chakrajutsu.client.LandingFx.seen(payload.entityId(), payload.fall());
            });
        });
        registrar.playBidirectional(KunaiThrowPayload.TYPE, KunaiThrowPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.item.KunaiThrow.start(player, payload.style());
                else net.chakrajutsu.client.KunaiStance.thrown(payload.entityId(), payload.style());
            });
        });
        registrar.playToClient(TargetFlashPayload.TYPE, TargetFlashPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.TargetFlash.on(payload)));
        registrar.playToClient(KunaiWavePayload.TYPE, KunaiWavePayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.KunaiWaves.on(payload)));
        registrar.playBidirectional(KunaiPackPayload.TYPE, KunaiPackPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.item.KunaiVolley.gather(player, payload.want());
                else net.chakrajutsu.client.KunaiStance.pack(payload);
            });
        });
        registrar.playToClient(KunaiSensePayload.TYPE, KunaiSensePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.TensionVignette.kunai(payload));
        });
        registrar.playToClient(FxPayload.TYPE, FxPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.PixelFx.spawn(payload)));
        registrar.playToClient(WeaponGlowPayload.TYPE, WeaponGlowPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> ClientState.setWeaponGlow(payload.entityId(), payload.packed()));
        });
        registrar.playToClient(WeightDropPayload.TYPE, WeightDropPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.WeightDropClient.on(payload)));
        registrar.playToClient(QuakePayload.TYPE, QuakePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.QuakeClient.add(payload.x(), payload.y(), payload.z(), payload.radius()));
        });
        registrar.playToClient(FlashPayload.TYPE, FlashPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.ChakraFlash.add(payload)));
        registrar.playToClient(HandJutsuPayload.TYPE, HandJutsuPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.HandJutsuFx.set(payload)));
        registrar.playToClient(FireBreathPayload.TYPE, FireBreathPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.FireFx.set(payload)));
        registrar.playToClient(BijuPayload.TYPE, BijuPayload.STREAM_CODEC, (payload, ctx) -> ctx.enqueueWork(() -> net.chakrajutsu.client.BijuCloak.set(payload)));
        registrar.playToClient(WaterWallPayload.TYPE, WaterWallPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.WaterWallClient.add(payload.x(), payload.y(), payload.z(), payload.height(), payload.ticks()));
        });
        registrar.playBidirectional(TransformFormsPayload.TYPE, TransformFormsPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.Transform.choose(player, payload.chosen());
                else net.chakrajutsu.client.TransformRender.forms(payload.forms(), payload.chosen());
            });
        });
        registrar.playToClient(TransformPayload.TYPE, TransformPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.TransformRender.set(payload.entityId(), payload.form()));
        });
        registrar.playToClient(ShroudPayload.TYPE, ShroudPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> ClientState.setShroud(payload.entityId(), payload.packed(), payload.points()));
        });
        registrar.playToClient(BodyStatePayload.TYPE, BodyStatePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> ClientState.setBody(payload.entityId(), payload.flags()));
        });
        registrar.playToServer(WallSlipPayload.TYPE, WallSlipPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.WallTraining.onSlip(player, payload.climbed());
            });
        });
        registrar.playToServer(WallMarkPayload.TYPE, WallMarkPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.WallTraining.onMark(player, payload.pos());
            });
        });
        registrar.playToServer(StopTechniquePayload.TYPE, StopTechniquePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.FireBreath.stop(player);
            });
        });
        registrar.playToServer(ClanActionPayload.TYPE, ClanActionPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.Clans.onAction(player, payload.kind(), payload.text());
            });
        });
        registrar.playToClient(ClanPayload.TYPE, ClanPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.ClanScreen.set(payload));
        });
        registrar.playToClient(LimbSyncPayload.TYPE, LimbSyncPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                ClientState.legs = payload.legs();
                ClientState.torso = payload.torso();
                ClientState.hand = payload.hand();
                ClientState.weapon = payload.weapon();
                ClientState.control = payload.control();
                ClientState.agility = payload.agility();
                ClientState.speed = payload.speed();
                ClientState.strength = payload.strength();
                ClientState.tension = payload.tension();
                ClientState.horror = payload.horror();
                ClientState.sustaining = payload.sustaining();
                ClientState.eyes = payload.eyes();
                ClientState.ally = payload.ally();
                ClientState.from = payload.from();
                ClientState.weak = (payload.condition() & LimbSyncPayload.WEAK) != 0;
                ClientState.hudOff = (payload.condition() & LimbSyncPayload.NO_HUD) != 0;
                ClientState.faint = (payload.condition() & LimbSyncPayload.FAINT) != 0;
            ClientState.overload = (payload.condition() & LimbSyncPayload.OVERLOAD) != 0;
            ClientState.ramPumping = (payload.condition() & LimbSyncPayload.RAM) != 0;
            });
        });
        registrar.playToClient(ChakraSyncPayload.TYPE, ChakraSyncPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                ClientState.spirit = payload.spirit();
                ClientState.spiritMax = payload.spiritMax();
                ClientState.body = payload.body();
                ClientState.bodyMax = payload.bodyMax();
                ClientState.prepared = Jutsu.byId(payload.prepared());
                ClientState.infusing = payload.infusing();
                ClientState.meditation = payload.meditation();
                ClientState.handFocus = payload.handFocus();
                ClientState.shuriken = payload.shuriken();
                ClientState.arts = payload.arts();
            });
        });
        registrar.playBidirectional(DuelPayload.TYPE, DuelPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.Taijutsu.onPayload(player, payload);
                else net.chakrajutsu.client.Duel.onPayload(payload);
            });
        });
        registrar.playBidirectional(BloodColorPayload.TYPE, BloodColorPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) net.chakrajutsu.jutsu.BloodColors.onPayload(player, payload.rgb());
                else net.chakrajutsu.client.BloodColor.set(payload.player(), payload.rgb());
            });
        });
        registrar.playToServer(TeethActionPayload.TYPE, TeethActionPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (payload.kind() == TeethActionPayload.SLOT || payload.kind() == TeethActionPayload.BAG) {
                    net.chakrajutsu.item.Teeth.swap(player, payload.slot(), payload.kind() == TeethActionPayload.BAG);
                } else net.chakrajutsu.item.Teeth.onAction(player, payload.kind(), payload.stack());
            });
        });
        registrar.playToClient(TeethPayload.TYPE, TeethPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.TeethItem.setSlot(payload.entityId(), payload.stack()));
        });
        registrar.playToClient(EyesPayload.TYPE, EyesPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.EyeGlow.set(payload));
        });
        registrar.playToClient(AimLocksPayload.TYPE, AimLocksPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.AimMarks.set(payload.ids(), payload.locks()));
        });
        registrar.playToClient(SnapPayload.TYPE, SnapPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> payload.apply(ctx.player().level()));
        });
        registrar.playToClient(FlickerBehindPayload.TYPE, FlickerBehindPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.FlickerSmear.start(payload));
        });
        registrar.playToClient(MistPayload.TYPE, MistPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.MistClient.set(payload.clouds()));
        });
        registrar.playToClient(DevAuraPayload.TYPE, DevAuraPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.DevSense.self(payload.aura(), payload.charged()));
        });
        registrar.playToClient(DevChakraPayload.TYPE, DevChakraPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> net.chakrajutsu.client.DevChakraHud.set(payload.lines()));
        });
        registrar.playToClient(CloneCountPayload.TYPE, CloneCountPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> net.chakrajutsu.client.CloneIcons.on(payload)));
        registrar.playToClient(InfuseMarkPayload.TYPE, InfuseMarkPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> ClientState.onInfuseMark(payload.kind()));
        });
        registrar.playToClient(SkillSyncPayload.TYPE, SkillSyncPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                ClientState.training = Jutsu.byId(payload.training());
                ClientState.sealUses = payload.sealUses().stream().mapToInt(Integer::intValue).toArray();
                ClientState.jutsuCounts = payload.jutsuCounts().stream().mapToInt(Integer::intValue).toArray();
                ClientState.unlockedMask = payload.unlocked();
            });
        });
    }

    private ModNetwork() {}
}
