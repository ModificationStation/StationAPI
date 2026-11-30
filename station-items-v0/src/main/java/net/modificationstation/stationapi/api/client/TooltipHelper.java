package net.modificationstation.stationapi.api.client;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.modificationstation.stationapi.api.StationAPI;
import net.modificationstation.stationapi.api.client.event.gui.screen.container.TooltipBuildEvent;
import net.modificationstation.stationapi.api.client.item.CustomTooltipProvider;

import java.util.ArrayList;
import java.util.Arrays;

public class TooltipHelper {

    /**
     * Public helper that returns the whole tooltip for an ItemStack
     */
    public static ArrayList<String> getTooltipForItemStack(String originalTooltip, ItemStack itemStack, PlayerInventory playerInventory, HandledScreen container) {
        ArrayList<String> tooltip = new ArrayList<>(8);
        CustomTooltipProvider provider = null;

        if (itemStack.getItem() instanceof CustomTooltipProvider itemProvider) {
            provider = itemProvider;
        } else if (itemStack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof CustomTooltipProvider blockProvider) {
            provider = blockProvider;
        }

        if (provider != null) {
            // Call the deprecated method for now to not immediately break existing mods
            //noinspection removal
            tooltip.addAll(Arrays.asList(provider.getTooltip(itemStack, originalTooltip)));

            // Then call the new method passing in the existing tooltip
            provider.getTooltip(tooltip, itemStack, originalTooltip);
        } else {
            tooltip.add(originalTooltip);
        }

        StationAPI.EVENT_BUS.post(TooltipBuildEvent.builder()
                .tooltip(tooltip)
                .inventory(playerInventory)
                .container(container)
                .itemStack(itemStack)
                .build()
        );

        return tooltip;
    }
}
