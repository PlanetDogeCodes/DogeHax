package dev.dogehax.feature;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.util.UseKeyManager;
import dev.dogehax.feature.impl.core.ClickGuiFeature;
import dev.dogehax.feature.impl.core.ConfigFeature;
import dev.dogehax.feature.impl.render.fullbright.FullBrightFeature;

import java.util.*;

public class FeatureManager {
    public final ArrayList<Feature> features = new ArrayList<>();

    public void init() {
        features.add(new ClickGuiFeature());
        features.add(new ConfigFeature());
        features.add(new FullBrightFeature());

        features.add(new dev.dogehax.feature.impl.combat.KillAuraFeature());
        features.add(new dev.dogehax.feature.impl.combat.TriggerBotFeature());
        features.add(new dev.dogehax.feature.impl.combat.CriticalsFeature());
        features.add(new dev.dogehax.feature.impl.combat.VelocityFeature());
        features.add(new dev.dogehax.feature.impl.combat.ReachFeature());
        features.add(new dev.dogehax.feature.impl.combat.AutoTotemFeature());
        features.add(new dev.dogehax.feature.impl.combat.AimAssistFeature());
        features.add(new dev.dogehax.feature.impl.combat.AnchorAuraFeature());
        features.add(new dev.dogehax.feature.impl.combat.AntiAnvilFeature());
        features.add(new dev.dogehax.feature.impl.combat.ArrowDodgeFeature());
        features.add(new dev.dogehax.feature.impl.combat.AutoArmorFeature());
        features.add(new dev.dogehax.feature.impl.combat.AutoWeaponFeature());
        features.add(new dev.dogehax.feature.impl.combat.AntiBotFeature());
        features.add(new dev.dogehax.feature.impl.combat.CrystalAuraFeature());
        features.add(new dev.dogehax.feature.impl.combat.SurroundFeature());
        features.add(new dev.dogehax.feature.impl.combat.AutoCityFeature());
        features.add(new dev.dogehax.feature.impl.combat.BedAuraFeature());
        features.add(new dev.dogehax.feature.impl.combat.HitboxesFeature());
        features.add(new dev.dogehax.feature.impl.combat.BowAimbotFeature());
        features.add(new dev.dogehax.feature.impl.combat.BowSpamFeature());
        features.add(new dev.dogehax.feature.impl.combat.MaceKillFeature());
        features.add(new dev.dogehax.feature.impl.movement.SprintFeature());
        features.add(new dev.dogehax.feature.impl.movement.NoPushFeature());
        features.add(new dev.dogehax.feature.impl.movement.NoPitchLimitFeature());
        features.add(new dev.dogehax.feature.impl.movement.FlightFeature());
        features.add(new dev.dogehax.feature.impl.movement.SpeedFeature());
        features.add(new dev.dogehax.feature.impl.movement.StepFeature());
        features.add(new dev.dogehax.feature.impl.movement.AutoJumpFeature());
        features.add(new dev.dogehax.feature.impl.movement.NoJumpDelayFeature());
        features.add(new dev.dogehax.feature.impl.movement.JesusFeature());
        features.add(new dev.dogehax.feature.impl.movement.AutoWalkFeature());
        features.add(new dev.dogehax.feature.impl.movement.AirJumpFeature());
        features.add(new dev.dogehax.feature.impl.movement.AntiVoidFeature());
        features.add(new dev.dogehax.feature.impl.movement.BlinkFeature());
        features.add(new dev.dogehax.feature.impl.movement.ClickTPFeature());
        features.add(new dev.dogehax.feature.impl.movement.ElytraBoostFeature());
        features.add(new dev.dogehax.feature.impl.movement.ElytraFlyFeature());
        features.add(new dev.dogehax.feature.impl.movement.FastFallFeature());
        features.add(new dev.dogehax.feature.impl.movement.EntityControlFeature());
        features.add(new dev.dogehax.feature.impl.movement.FastClimbFeature());
        features.add(new dev.dogehax.feature.impl.movement.HighJumpFeature());
        features.add(new dev.dogehax.feature.impl.movement.LongJumpFeature());
        features.add(new dev.dogehax.feature.impl.movement.ParkourFeature());
        features.add(new dev.dogehax.feature.impl.movement.ReverseStepFeature());
        features.add(new dev.dogehax.feature.impl.movement.SafeWalkFeature());
        features.add(new dev.dogehax.feature.impl.movement.SlippyFeature());
        features.add(new dev.dogehax.feature.impl.movement.SneakFeature());
        features.add(new dev.dogehax.feature.impl.movement.SpiderFeature());
        features.add(new dev.dogehax.feature.impl.movement.ScaffoldFeature());
        features.add(new dev.dogehax.feature.impl.player.NoFallFeature());
        features.add(new dev.dogehax.feature.impl.player.AntiAFKFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoRespawnFeature());
        features.add(new dev.dogehax.feature.impl.player.FastPlaceFeature());
        features.add(new dev.dogehax.feature.impl.player.FastBreakFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoToolFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoEatFeature());
        features.add(new dev.dogehax.feature.impl.player.AntiHungerFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoClickerFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoFishFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoGapFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoSoupFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoPotFeature());
        features.add(new dev.dogehax.feature.impl.player.FastEatFeature());
        features.add(new dev.dogehax.feature.impl.player.NoEntityTraceFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoLogFeature());
        features.add(new dev.dogehax.feature.impl.player.EXPThrowerFeature());
        features.add(new dev.dogehax.feature.impl.player.InstantRebrekFeature());
        features.add(new dev.dogehax.feature.impl.player.NoRotateFeature());
        features.add(new dev.dogehax.feature.impl.player.NoSlowFeature());
        features.add(new dev.dogehax.feature.impl.player.InvMoveFeature());
        features.add(new dev.dogehax.feature.impl.player.ChestStealerFeature());
        features.add(new dev.dogehax.feature.impl.player.MidClickPearlFeature());
        features.add(new dev.dogehax.feature.impl.player.HopperDupeFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoDropFeature());
        features.add(new dev.dogehax.feature.impl.player.AutoReplenishFeature());
        features.add(new dev.dogehax.feature.impl.render.ESPFeature());
        features.add(new dev.dogehax.feature.impl.render.TracersFeature());
        features.add(new dev.dogehax.feature.impl.render.BlockESPFeature());
        features.add(new dev.dogehax.feature.impl.render.HoleESPFeature());
        features.add(new dev.dogehax.feature.impl.render.ZoomFeature());
        features.add(new dev.dogehax.feature.impl.render.ModuleListFeature());
        features.add(new dev.dogehax.feature.impl.render.WatermarkFeature());
        features.add(new dev.dogehax.feature.impl.render.InfoHUDFeature());
        features.add(new dev.dogehax.feature.impl.render.NoWeatherFeature());
        features.add(new dev.dogehax.feature.impl.render.BreadcrumbsFeature());
        features.add(new dev.dogehax.feature.impl.render.EntityOwnerFeature());
        features.add(new dev.dogehax.feature.impl.render.LightOverlayFeature());
        features.add(new dev.dogehax.feature.impl.render.LogoutSpotsFeature());
        features.add(new dev.dogehax.feature.impl.render.NametagsFeature());
        features.add(new dev.dogehax.feature.impl.render.StorageESPFeature());
        features.add(new dev.dogehax.feature.impl.render.TimeChangerFeature());
        features.add(new dev.dogehax.feature.impl.render.TrailFeature());
        features.add(new dev.dogehax.feature.impl.render.TrajectoriesFeature());
        features.add(new dev.dogehax.feature.impl.render.TunnelESPFeature());
        features.add(new dev.dogehax.feature.impl.render.VoidESPFeature());
        features.add(new dev.dogehax.feature.impl.render.WeatherChangerFeature());
        features.add(new dev.dogehax.feature.impl.render.FreecamFeature());
        features.add(new dev.dogehax.feature.impl.render.NoRenderFeature());
        features.add(new dev.dogehax.feature.impl.render.NameProtectFeature());
        features.add(new dev.dogehax.feature.impl.render.InvisSeeFeature());
        features.add(new dev.dogehax.feature.impl.render.CameraNoClipFeature());
        features.add(new dev.dogehax.feature.impl.render.ChamsFeature());
        features.add(new dev.dogehax.feature.impl.render.KeystrokesFeature());
        features.add(new dev.dogehax.feature.impl.render.ArmorHUDFeature());
        features.add(new dev.dogehax.feature.impl.render.PotionHUDFeature());
        features.add(new dev.dogehax.feature.impl.render.TargetHUDFeature());
        features.add(new dev.dogehax.feature.impl.render.ComboCounterFeature());
        features.add(new dev.dogehax.feature.impl.render.NoHurtCamFeature());
        features.add(new dev.dogehax.feature.impl.misc.ColorConfigFeature());
        features.add(new dev.dogehax.feature.impl.misc.TimerFeature());
        features.add(new dev.dogehax.feature.impl.misc.SpammerFeature());
        features.add(new dev.dogehax.feature.impl.misc.AntiPacketKickFeature());
        features.add(new dev.dogehax.feature.impl.misc.AutoBreedFeature());
        features.add(new dev.dogehax.feature.impl.misc.AutoMountFeature());
        features.add(new dev.dogehax.feature.impl.misc.AutoNametagFeature());
        features.add(new dev.dogehax.feature.impl.misc.AutoShearerFeature());
        features.add(new dev.dogehax.feature.impl.misc.EndermanLookFeature());
        features.add(new dev.dogehax.feature.impl.misc.ExcavatorFeature());
        features.add(new dev.dogehax.feature.impl.misc.LiquidFillerFeature());
        features.add(new dev.dogehax.feature.impl.misc.NotifierFeature());
        features.add(new dev.dogehax.feature.impl.misc.NukerFeature());
        features.add(new dev.dogehax.feature.impl.misc.PacketCancellerFeature());
        features.add(new dev.dogehax.feature.impl.misc.PacketLoggerFeature());
        features.add(new dev.dogehax.feature.impl.misc.ServerSpoofFeature());
        features.add(new dev.dogehax.feature.impl.misc.SpawnProoferFeature());
        features.add(new dev.dogehax.feature.impl.misc.StashFinderFeature());
        features.add(new dev.dogehax.feature.impl.misc.VeinMinerFeature());
        features.add(new dev.dogehax.feature.impl.misc.MiddleClickFriendFeature());
        features.add(new dev.dogehax.feature.impl.misc.AutoAcceptFeature());
        features.add(new dev.dogehax.feature.impl.misc.AutoSignFeature());

        for (Feature f : features) {
            if (f.alwaysOn()) f.forceEnable();
        }

        // config loads last: every feature must exist before it is applied
        try {
            dev.dogehax.config.ConfigManager.load();
        } catch (Throwable t) {
            System.err.println("[DogeHax] config boot load error: " + t);
        }
    }

    public ArrayList<Feature> getFeatures() {
        return features;
    }

    public <T extends Feature> T getFeature(Class<T> clarse) {
        for (Feature f : features) {
            if (clarse.isInstance(f)) return clarse.cast(f);
        }
        return null;
    }

    public ArrayList<Feature> getFeaturesByCategory(Category c) {
        ArrayList<Feature> list = new ArrayList<>();
        for (Feature f : features) {
            if (f.getFeatureCategory() == c) list.add(f);
        }
        return list;
    }

    public void onUpdate() {
        UseKeyManager.beginTick();
        try {
            try {
                dev.dogehax.config.ConfigManager.tick();
                dev.dogehax.config.ConfigManager.pollImport();
            } catch (Throwable t) {
                System.err.println("[DogeHax] config tick error: " + t);
            }
            try {
                dev.dogehax.tuffx.TuffXClient.tick();
                dev.dogehax.tuffx.TuffXClient.tickSlotOverrides();
                dev.dogehax.tuffx.ModernInventory.tick();
            } catch (Throwable t) {
                System.err.println("[DogeHax] TuffX tick dispatch error: " + t);
            }
            try {
                dev.dogehax.modern.ModernProjectileResolver.tick();
            } catch (Throwable t) {
                System.err.println("[DogeHax] projectile resolver tick error: " + t);
            }
            try {
                dev.dogehax.tuffx.ModernAnchorTracker.tick();
            } catch (Throwable t) {
                System.err.println("[DogeHax] anchor tracker tick error: " + t);
            }
            // polled here: the ClickGui feature is disabled while closed, so its own onUpdate never runs
            try {
                dev.dogehax.feature.impl.core.ClickGuiFeature.consumePendingOpen();
            } catch (Throwable t) {
                System.err.println("[DogeHax] gui open dispatch error: " + t);
            }
            // polled here: a charge in flight must still land after the module is switched off
            try {
                dev.dogehax.feature.impl.combat.MaceKillFeature.tickLanding();
            } catch (Throwable t) {
                System.err.println("[DogeHax] mace landing tick error: " + t);
            }
            for (Feature feature : features) {
                if (feature.isEnabled()) {
                    try {
                        feature.onUpdate();
                    } catch (Throwable t) {
                        logFeatureError("onUpdate", feature, t);
                    }
                }
            }
        } finally {
            UseKeyManager.endTick();
        }
    }

    public void onRender3D(float partialTicks) {
        // must run first: projectors need this frame's matrices before any feature touches GL state
        try {
            dev.dogehax.util.ProjectionUtil.beginFrame(partialTicks);
        } catch (Throwable t) {
            System.err.println("[DogeHax] projection capture error: " + t);
        }
        try {
            dev.dogehax.tuffx.TuffXClient.renderWorld(partialTicks);
        } catch (Throwable t) {
            System.err.println("[DogeHax] TuffX render dispatch error: " + t);
        }
        for (Feature feature : features) {
            if (feature.isEnabled()) {
                try {
                    feature.onRender3D(partialTicks);
                } catch (Throwable t) {
                    logFeatureError("onRender3D", feature, t);
                }
            }
        }
    }

    public void onRender2D() {
        for (Feature feature : features) {
            if (feature.isEnabled()) {
                try {
                    feature.onRender2D();
                } catch (Throwable t) {
                    logFeatureError("onRender2D", feature, t);
                }
            }
        }
    }

    public void onWorldUnload() {
        for (Feature f : features) {
            try {
                f.onWorldUnload();
            } catch (Throwable t) {
                logFeatureError("onWorldUnload", f, t);
            }
        }
    }

    public void onEvent(Event e){
        try {
            dev.dogehax.feature.impl.combat.MaceKillFeature.interceptAlways(e);
        } catch (Throwable ignored) {
        }
        for(Feature f : features){
            if(f.isEnabled()){
                try {
                    f.onEvent(e);
                } catch (Throwable t) {
                    logFeatureError("onEvent", f, t);
                }
            }
        }
    }

    private static void logFeatureError(String hook, Feature f, Throwable t) {
        System.err.println("[DogeHax] module error in " + hook + " of " + f.getFeatureName() + ": " + t);
    }
}   
