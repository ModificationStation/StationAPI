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
    @Deprecated
    @NotNull 
    default String[] getTooltip(ItemStack stack, String originalTooltip) {
        return new String[0];
    }

    /**
     * Add tooltip lines to the tooltip ArrayList.
     * <p>Supports formatting codes.
     */
    void getTooltip(ArrayList<String> tooltip, ItemStack stack, String originalTooltip);
}
