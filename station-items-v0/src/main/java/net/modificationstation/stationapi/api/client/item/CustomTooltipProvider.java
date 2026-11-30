package net.modificationstation.stationapi.api.client.item;

import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;

/**
 * Can be implemented on Items, BlockItems and Blocks.
 * BlockItems take precedence over Blocks if both have this implemented.
 */
public interface CustomTooltipProvider {
    /**
     * @return An array of Strings, each new array entry is a new line. Supports formatting codes.
     * @deprecated Use {@link #getTooltip(ArrayList, ItemStack, String)} instead.
     */
    @Deprecated(forRemoval = true, since = "2.0.0-alpha.6.6")
    @NotNull 
    default String[] getTooltip(ItemStack stack, String originalTooltip) {
        return new String[0];
    }

    /**
     * Add tooltip lines to the tooltip ArrayList.
     * <p>Supports formatting codes.
     */
    default void getTooltip(ArrayList<String> tooltip, ItemStack stack, String originalTooltip) {
        // TODO: Remove the default when old method gets deprecated, this is only default to preserve backwards compatibility, probably alpha 7
    }
}
