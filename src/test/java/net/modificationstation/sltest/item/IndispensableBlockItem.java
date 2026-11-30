package net.modificationstation.sltest.item;

import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.modificationstation.sltest.block.Blocks;
import net.modificationstation.stationapi.api.client.item.CustomTooltipProvider;
import net.modificationstation.stationapi.api.dispenser.ItemDispenseContext;
import net.modificationstation.stationapi.api.item.CustomDispenseBehavior;

import java.util.ArrayList;

public class IndispensableBlockItem extends BlockItem implements CustomDispenseBehavior, CustomTooltipProvider {
    public IndispensableBlockItem(int i) {
        super(i);
    }

    @Override
    public void dispense(ItemDispenseContext context) {
        World world = context.dispenser.world;
        BlockPos pos = context.getFacingBlockPos();
        if (world.getBlockId(pos.x, pos.y, pos.z) == 0) {
            world.setBlock(pos.x, pos.y, pos.z, Blocks.INDISPENSABLE_BLOCK.get().id);
            world.playSound((float)pos.x + 0.5f, (float)pos.y + 0.5f, (float)pos.z + 0.5f, Blocks.INDISPENSABLE_BLOCK.get().soundGroup.getSound(), (Blocks.INDISPENSABLE_BLOCK.get().soundGroup.getVolume() + 1.0f) / 2.0f, Blocks.INDISPENSABLE_BLOCK.get().soundGroup.getPitch() * 0.8f);
        }
    }

    @Override
    public void getTooltip(ArrayList<String> tooltip, ItemStack stack, String originalTooltip) {
        tooltip.add(originalTooltip);
        tooltip.add("Dispensers can only place this block");
    }
}
