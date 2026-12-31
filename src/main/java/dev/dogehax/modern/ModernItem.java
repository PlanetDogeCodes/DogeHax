package dev.dogehax.modern;

import net.minecraft.item.Item;

public class ModernItem extends Item {

        private final String modernName;

        public ModernItem(String name) {
                this.modernName = name;
                this.setMaxStackSize(64);
                this.setUnlocalizedName("dogehax_" + name);
        }

        public String getModernName() {
                return this.modernName;
        }

        // the placeholder's unlocalized name has no lang entry
        @Override
        public String getItemStackDisplayName(net.minecraft.item.ItemStack stack) {
                try {
                        String label = ModernResolver.cleanDisplayName(this.modernName);
                        if (label != null && !label.isEmpty()) {
                                return label;
                        }
                } catch (Throwable ignored) {
                }
                return super.getItemStackDisplayName(stack);
        }
}
