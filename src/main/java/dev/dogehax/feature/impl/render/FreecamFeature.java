package dev.dogehax.feature.impl.render;

import dev.dogehax.Category;
import dev.dogehax.event.Event;
import dev.dogehax.event.impl.EventReceivePacket;
import dev.dogehax.feature.Feature;
import dev.dogehax.settings.impl.BooleanSetting;
import dev.dogehax.settings.impl.DoubleSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.network.play.server.SPacketRespawn;
import net.minecraft.network.play.server.SPacketUpdateHealth;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class FreecamFeature extends Feature {

    public static DoubleSetting speed = new DoubleSetting("Speed", 1.0, 0.0, 3.0, 0.05);

    public static DoubleSetting speedScroll = new DoubleSetting("SpeedScroll", 0.0, 0.0, 2.0, 0.25);

    public static BooleanSetting staySneaking = new BooleanSetting("StaySneaking", true);

    public static BooleanSetting toggleOnDamage = new BooleanSetting("ToggleOnDamage", false);

    public static BooleanSetting toggleOnDeath = new BooleanSetting("ToggleOnDeath", false);

    public static BooleanSetting toggleOnLog = new BooleanSetting("ToggleOnLog", true);

    public static BooleanSetting reloadChunks = new BooleanSetting("ReloadChunks", true);

    public static BooleanSetting showHands = new BooleanSetting("ShowHands", true);

    public static BooleanSetting rotate = new BooleanSetting("Rotate", false);

    public static BooleanSetting staticView = new BooleanSetting("Static", true);

    public double x, y, z, prevX, prevY, prevZ;

    public float yaw, pitch, lastYaw, lastPitch;

    private static volatile double speedValue = 1.0;

    private static volatile boolean forward, backward, right, left, up, down;

    private static boolean mouseMovedThisFrame;

    private FreecamCamera camera;

    private boolean wasSneaking;

    private int prevThirdPerson;
    private boolean prevViewBobbing;

    private boolean staticWasApplied;

    private static volatile float spoofYaw = Float.NaN; // NaN = no spoof this tick
    private static volatile float spoofPitch = Float.NaN;

    private static volatile boolean active = false;

    private boolean started = false;

    private World worldAtEnable;

    // set on exit paths where a new world is loading next; the disable-side reload is then skipped
    private boolean skipNextReload = false;

    private static double lastSliderSpeed = 1.0;

    public FreecamFeature() {
        super("Freecam", Category.Render, "Move the camera away from your body");
        settings.add(speed);
        settings.add(speedScroll);
        settings.add(staySneaking);
        settings.add(toggleOnDamage);
        settings.add(toggleOnDeath);
        settings.add(toggleOnLog);
        settings.add(reloadChunks);
        settings.add(showHands);
        settings.add(rotate);
        settings.add(staticView);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.player == null || mc.world == null) {
            // no world (menu or config restore): refuse, and skip the undo hooks since nothing was touched
            silentlyDisable();
            return;
        }
        started = false;
        worldAtEnable = mc.world;
        skipNextReload = false;

        Vec3d eye = mc.player.getPositionEyes(1.0F);
        x = prevX = eye.xCoord;
        y = prevY = eye.yCoord;
        z = prevZ = eye.zCoord;
        yaw = lastYaw = mc.player.rotationYaw;
        pitch = lastPitch = mc.player.rotationPitch;

        // third-person-front renders the view mirrored, so flip it
        if (mc.gameSettings.thirdPersonView == 2) {
            yaw += 180.0F;
            pitch *= -1.0F;
            lastYaw = yaw;
            lastPitch = pitch;
        }

        wasSneaking = mc.gameSettings.keyBindSneak.isKeyDown();
        prevThirdPerson = mc.gameSettings.thirdPersonView;
        prevViewBobbing = mc.gameSettings.viewBobbing;
        mc.gameSettings.thirdPersonView = 0;
        staticWasApplied = staticView.getSettingValue();
        if (staticWasApplied) {
            mc.gameSettings.viewBobbing = false;
        }
        // gameSettings are now modified; disable must undo them even if the rest of enable throws
        started = true;

        camera = new FreecamCamera(mc.world, mc.player.getGameProfile());
        syncCamera();
        mc.setRenderViewEntity(camera);

        // copy held keys into the camera flags before releasing the binds, so hold-W-then-toggle keeps flying
        unpressModuleKeys();
        if (mc.currentScreen == null) {
            forward = mc.gameSettings.keyBindForward.isKeyDown();
            backward = mc.gameSettings.keyBindBack.isKeyDown();
            right = mc.gameSettings.keyBindRight.isKeyDown();
            left = mc.gameSettings.keyBindLeft.isKeyDown();
            up = mc.gameSettings.keyBindJump.isKeyDown();
            down = mc.gameSettings.keyBindSneak.isKeyDown();
        }
        unpressMovementBinds();

        speedValue = speed.getSettingValue();
        lastSliderSpeed = speedValue;
        active = true;

        if (reloadChunks.getSettingValue() && mc.renderGlobal != null) {
            mc.renderGlobal.loadRenderers();
        }
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!active || mc == null) return;

        if (mc.player == null || mc.world == null || camera == null || camera.world != mc.world
                        || (mc.getRenderViewEntity() != null && mc.getRenderViewEntity() != camera)) {
            toggle();
            return;
        }

        if (mc.gameSettings.thirdPersonView != 0) {
            mc.gameSettings.thirdPersonView = 0;
        }
        boolean nowStatic = staticView.getSettingValue();
        if (nowStatic && !staticWasApplied) {
            staticWasApplied = true;
            prevViewBobbing = mc.gameSettings.viewBobbing;
            mc.gameSettings.viewBobbing = false;
        } else if (!nowStatic && staticWasApplied) {
            staticWasApplied = false;
            mc.gameSettings.viewBobbing = prevViewBobbing;
        } else if (staticWasApplied && mc.gameSettings.viewBobbing) {
            mc.gameSettings.viewBobbing = false;
        }

        unpressMovementBinds();

        if (speed.getSettingValue() != lastSliderSpeed) {
            lastSliderSpeed = speed.getSettingValue();
            speedValue = lastSliderSpeed;
        }

        Vec3d fwd = Vec3d.fromPitchYaw(0.0F, yaw);
        Vec3d rgt = Vec3d.fromPitchYaw(0.0F, yaw + 90.0F);
        double velX = 0.0, velY = 0.0, velZ = 0.0;

        double s = 0.5;
        if (mc.gameSettings.keyBindSprint.isKeyDown()) {
            s = 1.0;
        }

        boolean a = false;
        if (forward) {
            velX += fwd.xCoord * s * speedValue;
            velZ += fwd.zCoord * s * speedValue;
            a = true;
        }
        if (backward) {
            velX -= fwd.xCoord * s * speedValue;
            velZ -= fwd.zCoord * s * speedValue;
            a = true;
        }
        boolean b = false;
        if (right) {
            velX += rgt.xCoord * s * speedValue;
            velZ += rgt.zCoord * s * speedValue;
            b = true;
        }
        if (left) {
            velX -= rgt.xCoord * s * speedValue;
            velZ -= rgt.zCoord * s * speedValue;
            b = true;
        }
        if (a && b) {
            double diagonal = 1.0 / Math.sqrt(2.0);
            velX *= diagonal;
            velZ *= diagonal;
        }
        if (up) {
            velY += s * speedValue;
        }
        if (down) {
            velY -= s * speedValue;
        }

        prevX = x;
        prevY = y;
        prevZ = z;
        x += velX;
        y += velY;
        z += velZ;

        spoofYaw = Float.NaN;
        spoofPitch = Float.NaN;
        if (rotate.getSettingValue() && mc.objectMouseOver != null
                        && mc.objectMouseOver.typeOfHit != net.minecraft.util.math.RayTraceResult.Type.MISS) {
            Vec3d target = mc.objectMouseOver.hitVec;
            if (target == null && mc.objectMouseOver.entityHit != null) {
                target = new Vec3d(mc.objectMouseOver.entityHit.posX,
                                mc.objectMouseOver.entityHit.posY,
                                mc.objectMouseOver.entityHit.posZ);
            }
            if (target != null) {
                Vec3d eye = mc.player.getPositionEyes(1.0F);
                double dx = target.xCoord - eye.xCoord;
                double dy = target.yCoord - eye.yCoord;
                double dz = target.zCoord - eye.zCoord;
                double horiz = MathHelper.sqrt(dx * dx + dz * dz);
                spoofYaw = net.minecraft.util.math.MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
                spoofPitch = (float) (-Math.toDegrees(Math.atan2(dy, horiz)));
            }
        }

        syncCamera();
    }

    @Override
    public void onDisable() {
        Minecraft mc = Minecraft.getMinecraft();
        active = false;
        unpressModuleKeys();
        spoofYaw = Float.NaN;
        spoofPitch = Float.NaN;

        // the view restore runs even if enable threw midway, before started was set
        if (camera != null && mc.getRenderViewEntity() == camera && mc.player != null) {
            mc.setRenderViewEntity(mc.player);
        }
        camera = null;

        if (mc == null || !started) return;
        started = false;
        mc.gameSettings.thirdPersonView = prevThirdPerson;
        if (staticWasApplied) {
            mc.gameSettings.viewBobbing = prevViewBobbing;
        }

        // skip the reload when a world change is in flight: the incoming loadWorld rebuilds every renderer
        boolean worldChanged = mc.world != worldAtEnable;
        if (!skipNextReload && !worldChanged && reloadChunks.getSettingValue()
                        && mc.renderGlobal != null && mc.world != null) {
            mc.renderGlobal.loadRenderers();
        }
        skipNextReload = false;
    }

    // called from loadWorld; end the session before the menu renders
    @Override
    public void onWorldUnload() {
        if (!active) return;
        skipNextReload = true;
        toggle();
    }

    // onUpdate runs at 20 Hz; sync per frame so the view stays smooth
    @Override
    public void onRender3D(float partialTicks) {
        if (active) {
            syncCamera();
        }
    }

    private void syncCamera() {
        if (camera == null) return;
        camera.prevPosX = prevX;
        camera.prevPosY = prevY;
        camera.prevPosZ = prevZ;
        camera.lastTickPosX = prevX;
        camera.lastTickPosY = prevY;
        camera.lastTickPosZ = prevZ;
        camera.setPosition(x, y, z);
        camera.prevRotationYaw = lastYaw;
        camera.prevRotationPitch = lastPitch;
        camera.rotationYaw = yaw;
        camera.rotationPitch = pitch;
        camera.prevRotationYawHead = lastYaw;
        camera.rotationYawHead = yaw;
        camera.renderYawOffset = yaw;
        camera.prevRenderYawOffset = lastYaw;
    }

    // called from runTickKeyboard and runTickMouse; true means the input belongs to the camera
    public static boolean onKeyInput(int keyCode, boolean pressed) {
        if (!active) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null) return false;

        boolean mine;
        if (keyCode == mc.gameSettings.keyBindForward.getKeyCode()) {
            mine = true;
            if (mc.currentScreen == null) forward = pressed;
        } else if (keyCode == mc.gameSettings.keyBindBack.getKeyCode()) {
            mine = true;
            if (mc.currentScreen == null) backward = pressed;
        } else if (keyCode == mc.gameSettings.keyBindRight.getKeyCode()) {
            mine = true;
            if (mc.currentScreen == null) right = pressed;
        } else if (keyCode == mc.gameSettings.keyBindLeft.getKeyCode()) {
            mine = true;
            if (mc.currentScreen == null) left = pressed;
        } else if (keyCode == mc.gameSettings.keyBindJump.getKeyCode()) {
            mine = true;
            if (mc.currentScreen == null) up = pressed;
        } else if (keyCode == mc.gameSettings.keyBindSneak.getKeyCode()) {
            mine = true;
            if (mc.currentScreen == null) down = pressed;
        } else if (keyCode == mc.gameSettings.keyBindTogglePerspective.getKeyCode()) {
            // F5 is owned too: a third-person frame would show the mannequin
            mine = true;
        } else {
            mine = false;
        }
        if (!mine) return false;
        if (mc.currentScreen != null) unpressModuleKeys();
        return true;
    }

    private static FreecamFeature self() {
        if (dev.dogehax.DogeHax.featureManager == null) return null;
        return dev.dogehax.DogeHax.featureManager.getFeature(FreecamFeature.class);
    }

    private static void unpressModuleKeys() {
        forward = false;
        backward = false;
        right = false;
        left = false;
        up = false;
        down = false;
    }

    private static void unpressMovementBinds() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null) return;
        try {
            KeyBinding[] binds = {mc.gameSettings.keyBindForward, mc.gameSettings.keyBindBack,
                    mc.gameSettings.keyBindLeft, mc.gameSettings.keyBindRight,
                    mc.gameSettings.keyBindJump, mc.gameSettings.keyBindSneak};
            for (KeyBinding bind : binds) {
                if (bind.isKeyDown()) {
                    KeyBinding.setKeyBindState(bind.getKeyCode(), false);
                }
            }
        } catch (Throwable t) {
            System.err.println("[DogeHax] freecam unpress guard: " + t);
        }
    }

    public static void onScreenOpen() {
        if (!active) return;
        unpressModuleKeys();
    }

    // called from the vanilla wheel dispatch; true means the wheel changed the speed
    public static boolean onWheelHook(int direction) {
        if (!active || direction == 0) return false;
        double sens = speedScroll.getSettingValue();
        if (sens <= 0.0) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.currentScreen != null) return false;
        double value = direction > 0 ? 1.0 : -1.0;
        double next = speedValue + value * 0.25 * (sens * speedValue);
        if (next < 0.1) next = 0.1;
        speedValue = next;
        return true;
    }

    @Override
    public void onEvent(Event e) {
        if (!active) return;
        if (!(e instanceof EventReceivePacket)) return;
        Object packet = ((EventReceivePacket) e).getPacket();

        if (packet instanceof SPacketRespawn) {
            // only a dimension change skips the reload; a same-dimension respawn keeps this world
            Minecraft mcResp = Minecraft.getMinecraft();
            if (mcResp != null && mcResp.player != null
                            && ((SPacketRespawn) packet).getDimensionID() != mcResp.player.dimension) {
                skipNextReload = true;
            }
            toggle();
            return;
        }

        if (packet instanceof net.minecraft.network.play.server.SPacketDisconnect
                        && toggleOnLog.getSettingValue()) {
            skipNextReload = true;
            toggle();
            return;
        }

        if (packet instanceof SPacketUpdateHealth) {
            Minecraft mc = Minecraft.getMinecraft();
            SPacketUpdateHealth health = (SPacketUpdateHealth) packet;
            if (mc != null && mc.player != null) {
                float drop = mc.player.getHealth() - health.getHealth();
                if (drop > 0.0F && toggleOnDamage.getSettingValue()) {
                    toggle();
                } else if (health.getHealth() <= 0.0F && toggleOnDeath.getSettingValue()) {
                    toggle();
                }
            }
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static void changeLookDirection(double deltaX, double deltaY) {
        FreecamFeature f = self();
        if (f == null) return;
        // Entity.setAngles math; the prev anchors shift by the same delta so the view responds instantly
        float preYaw = f.yaw;
        float prePitch = f.pitch;
        f.yaw = (float) ((double) f.yaw + deltaX * 0.15D);
        f.pitch = (float) ((double) f.pitch - deltaY * 0.15D);
        f.pitch = MathHelper.clamp(f.pitch, -90.0F, 90.0F);
        f.lastYaw += f.yaw - preYaw;
        f.lastPitch += f.pitch - prePitch;
        mouseMovedThisFrame = true;
    }

    // called from updateCameraAndRender right after the mouse poll; an idle frame absorbs last into current
    public static void onFrameBegin() {
        if (!active) return;
        FreecamFeature f = self();
        if (f == null) return;
        if (!mouseMovedThisFrame) {
            f.lastYaw = f.yaw;
            f.lastPitch = f.pitch;
        }
        mouseMovedThisFrame = false;
        f.syncCamera();
    }

    public static float sendYaw(float realYaw) {
        float spoof = spoofYaw;
        return Float.isNaN(spoof) ? realYaw : spoof;
    }

    public static float sendPitch(float realPitch) {
        float spoof = spoofPitch;
        return Float.isNaN(spoof) ? realPitch : spoof;
    }

    public static boolean keepingPacketsFlowing() {
        return active;
    }

    public static boolean suppressingBodyPush() {
        return active;
    }

    public static boolean showingHands() {
        return !active || showHands.getSettingValue();
    }

    public static boolean stayingSneaked() {
        if (!active) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.player == null) return false;
        if (!staySneaking.getSettingValue() || !wasSneaking0()) return false;
        return !mc.player.capabilities.isFlying;
    }

    private static boolean wasSneaking0() {
        FreecamFeature f = self();
        return f != null && f.wasSneaking;
    }

    public static boolean suppressingOcclusion() {
        return active;
    }

    public static boolean excludingSelfTarget() {
        return active;
    }
}
