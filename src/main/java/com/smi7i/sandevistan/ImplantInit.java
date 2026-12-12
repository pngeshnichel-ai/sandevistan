package com.smi7i.sandevistan;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public class ImplantInit implements ModInitializer {
    @Override
    public void onInitialize() {
        ModAttachments.init();
        CyberwareMenu.init();

        PayloadTypeRegistry.serverboundPlay().register(OpenCyberwarePayload.TYPE, OpenCyberwarePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(OpenCyberwarePayload.TYPE,
                (payload, context) -> CyberwareMenu.openFor(context.player()));
        PayloadTypeRegistry.serverboundPlay().register(UseConsumablePayload.TYPE, UseConsumablePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseConsumablePayload.TYPE,
                (payload, context) -> ConsumableSlotServer.onUseKeyPressed(context.player()));
        ConsumableSlotServer.init();

        PayloadTypeRegistry.serverboundPlay().register(ActionPayload.TYPE, ActionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StatePayload.TYPE, StatePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ActiveUsersPayload.TYPE, ActiveUsersPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FreezePayload.TYPE, FreezePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(LegJumpPayload.TYPE, LegJumpPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(LegJumpPayload.TYPE,

                (payload, context) -> FortifiedAnklesServer.onChargeJump(context.player(), payload.charge()));

        FortifiedAnklesServer.init();

        PayloadTypeRegistry.serverboundPlay().register(LegDashPayload.TYPE, LegDashPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(LegDashPayload.TYPE,
                (payload, context) -> LeeroyLigamentServer.onDash(context.player(), payload.sandevistanBoosted()));

        LeeroyLigamentServer.init();

        PayloadTypeRegistry.serverboundPlay().register(MantisTogglePayload.TYPE, MantisTogglePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MantisTogglePayload.TYPE,
                (payload, context) -> MantisBladesServer.onToggle(context.player()));
        PayloadTypeRegistry.serverboundPlay().register(MantisLungePayload.TYPE, MantisLungePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MantisLungePayload.TYPE,
                (payload, context) -> MantisBladesServer.onLunge(context.player(), payload.targetEntityId()));
        MantisBladesServer.init();

        PayloadTypeRegistry.serverboundPlay().register(GorillaChargePayload.TYPE, GorillaChargePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(GorillaChargePayload.TYPE,
                (payload, context) -> GorillaArmsServer.onChargeState(context.player(), payload.charging()));
        PayloadTypeRegistry.serverboundPlay().register(GorillaSlamPayload.TYPE, GorillaSlamPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(GorillaSlamPayload.TYPE,
                (payload, context) -> GorillaArmsServer.onSlamRequest(context.player(), payload.airborne()));
        PayloadTypeRegistry.clientboundPlay().register(GorillaFxPayload.TYPE, GorillaFxPayload.CODEC);
        GorillaArmsServer.init();

        PayloadTypeRegistry.serverboundPlay().register(MonowireTogglePayload.TYPE, MonowireTogglePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MonowireTogglePayload.TYPE,
                (payload, context) -> MonowireServer.onToggle(context.player()));
        PayloadTypeRegistry.serverboundPlay().register(MonowireAttackPayload.TYPE, MonowireAttackPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MonowireAttackPayload.TYPE,
                (payload, context) -> MonowireServer.onWhipAttack(context.player(), payload.heavy(), payload.swingRight()));
        PayloadTypeRegistry.clientboundPlay().register(MonowireFxPayload.TYPE, MonowireFxPayload.CODEC);
        MonowireServer.init();

        PayloadTypeRegistry.serverboundPlay().register(QuickhackUploadPayload.TYPE, QuickhackUploadPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(QuickhackUploadPayload.TYPE,
                (payload, context) -> CyberdeckServer.onUploadRequest(context.player(), payload.targetEntityId(), payload.quickhackOrdinal()));
        PayloadTypeRegistry.serverboundPlay().register(QuickhackSelectPayload.TYPE, QuickhackSelectPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(QuickhackSelectPayload.TYPE,
                (payload, context) -> CyberdeckServer.onSelectQuickhack(context.player(), payload.quickhackOrdinal()));
        PayloadTypeRegistry.clientboundPlay().register(QuickhackFxPayload.TYPE, QuickhackFxPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CapriVoicePayload.TYPE, CapriVoicePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CapriLocateRequestPayload.TYPE, CapriLocateRequestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CapriWaypointPayload.TYPE, CapriWaypointPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CapriLocateRequestPayload.TYPE,
                (payload, context) -> CapriLocateServer.handleRequest(context.player(), payload));
        CapriLocateServer.init();

        PayloadTypeRegistry.serverboundPlay().register(CapriRadarRequestPayload.TYPE, CapriRadarRequestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CapriRadarResultPayload.TYPE, CapriRadarResultPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CapriRadarRequestPayload.TYPE,
                (payload, context) -> CapriRadarServer.handleRequest(context.player(), payload));
        CapriRadarServer.init();

        PayloadTypeRegistry.serverboundPlay().register(CapriRedstoneHackPayload.TYPE, CapriRedstoneHackPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CapriRedstoneHackPayload.TYPE,
                (payload, context) -> CapriRedstoneServer.handleRemoteHack(context.player(), payload));
        CapriRedstoneServer.init();

        PayloadTypeRegistry.serverboundPlay().register(PlsTogglePayload.TYPE, PlsTogglePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PlsTogglePayload.TYPE,
                (payload, context) -> PlsServer.onToggle(context.player()));
        PayloadTypeRegistry.serverboundPlay().register(PlsFirePayload.TYPE, PlsFirePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PlsSyncPayload.TYPE, PlsSyncPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PlsFirePayload.TYPE,
                (payload, context) -> PlsServer.onFireRequest(context.player(), payload.charged()));
        PlsServer.init();
        PayloadTypeRegistry.serverboundPlay().register(KiroshiStatePayload.TYPE, KiroshiStatePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(KiroshiStatePayload.TYPE,
                (payload, context) -> KiroshiServer.onClientState(context.player(), payload.scannerActive(), payload.priorityTargetId()));
        PayloadTypeRegistry.serverboundPlay().register(PerkActionPayload.TYPE, PerkActionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PerkSyncPayload.TYPE, PerkSyncPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PerkActionPayload.TYPE,
                (payload, context) -> PerkManager.onAction(context.player(), payload));
        PayloadTypeRegistry.serverboundPlay().register(AcrobatDashPayload.TYPE, AcrobatDashPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AcrobatDashPayload.TYPE,
                (payload, context) -> PerkManager.onAcrobatAirDash(context.player()));
        PayloadTypeRegistry.clientboundPlay().register(OpenRipperdocPayload.TYPE, OpenRipperdocPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(RipperdocUpgradePayload.TYPE, RipperdocUpgradePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RipperdocUpgradePayload.TYPE,
                (payload, context) -> CyberwareUpgradeManager.onUpgradeRequest(context.player(), payload.equipped(), payload.slotIndex()));
        PayloadTypeRegistry.serverboundPlay().register(RipperdocCraftPayload.TYPE, RipperdocCraftPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RipperdocCraftPayload.TYPE,
                (payload, context) -> RipperdocRecipes.onCraftRequest(context.player(), payload.recipeId()));
        CyberwareUpgradeManager.init();
        CapriStashManager.init();
        CyberwareLootManager.init();
        CyberdeckServer.init();
        CapriEventsServer.init();
        KiroshiServer.init();
        SkinImplantServer.init();
        SkeletonImplantServer.init();
        KatanaServer.init();
        CyberwareCapacity.init();
        PerkManager.init();

        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE,
                (payload, context) -> SandevistanManager.onAction(context.player(), payload.action()));

        SandevistanManager.init();
        com.smi7i.sandevistan.mech.MechManager.init(); // костюм-мех: вызов клавишей и посадка по ПКМ
    }

}
