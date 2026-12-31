package net.minecraft.util;

import net.minecraft.client.settings.GameSettings;
import dev.dogehax.feature.impl.movement.SneakFeature;

public class MovementInputFromOptions extends MovementInput {
        private final GameSettings gameSettings;

        public MovementInputFromOptions(GameSettings gameSettingsIn) {
                this.gameSettings = gameSettingsIn;
        }

	// DogeHax: InvMove - with a screen open the KeyBinding states freeze, so read the physical key
	private boolean pressed(net.minecraft.client.settings.KeyBinding kb) {
		if (kb.isKeyDown()) return true;
		if (!dev.dogehax.feature.impl.player.InvMoveFeature.movementOverride()) return false;
		int code = kb.getKeyCode();
		if (code < 0) {
			// a movement key bound to a MOUSE button (GameSettings' own
			// isKeyDown path): the raw read goes through the mouse instead
			return net.lax1dude.eaglercraft.Mouse.isButtonDown(code + 100);
		}
		return net.lax1dude.eaglercraft.Keyboard.isKeyDown(code);
	}

        public void updatePlayerMoveState() {
                this.moveStrafe = 0.0F;
                this.field_192832_b = 0.0F;

                if (pressed(this.gameSettings.keyBindForward)) {
                        ++this.field_192832_b;
                        this.forwardKeyDown = true;
                } else {
                        this.forwardKeyDown = false;
                }

                if (pressed(this.gameSettings.keyBindBack)) {
                        --this.field_192832_b;
                        this.backKeyDown = true;
                } else {
                        this.backKeyDown = false;
                }

                if (pressed(this.gameSettings.keyBindLeft)) {
                        ++this.moveStrafe;
                        this.leftKeyDown = true;
                } else {
                        this.leftKeyDown = false;
                }

                if (pressed(this.gameSettings.keyBindRight)) {
                        --this.moveStrafe;
                        this.rightKeyDown = true;
                } else {
                        this.rightKeyDown = false;
                }

                this.jump = pressed(this.gameSettings.keyBindJump);
                this.sneak = pressed(this.gameSettings.keyBindSneak);

                // DogeHax: Sneak - set the bit here so pose, eye height and packets all follow
                if (SneakFeature.sneaking != null && SneakFeature.sneaking.get()) {
                        this.sneak = true;
                }

                if (dev.dogehax.feature.impl.render.FreecamFeature.stayingSneaked()) {
                        this.sneak = true;
                }

                if (this.sneak) {
                        this.moveStrafe = (float) ((double) this.moveStrafe * 0.3D);
                        this.field_192832_b = (float) ((double) this.field_192832_b * 0.3D);
                }
        }
}
