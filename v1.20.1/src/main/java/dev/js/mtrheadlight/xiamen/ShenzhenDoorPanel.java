package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.pids.FuzhouDisplay;
import dev.js.mtrheadlight.xiamen.pids.ShenzhenDoorSigns;
import mtr.block.IBlock;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;

import static dev.js.mtrheadlight.xiamen.CornerRenderer.*;

final class ShenzhenDoorPanel {
    private ShenzhenDoorPanel() {}

    private static int mode(XiamenPsdBlocks.TileEntityXiamenPSDDoor leaf) {
        int opening = leaf.getOpenValue();
        // A zero delta observes MTR's interpolation without advancing the motion twice.
        float visible = leaf.getOpen(0);
        if (opening < leaf.lastLcdOpening) leaf.lcdClosing = true;
        if (opening > leaf.lastLcdOpening) leaf.lcdClosing = false;
        leaf.lastLcdOpening = opening;
        if (opening <= 0 && visible <= .001f) {
            leaf.lcdClosing = false;
            return 0;
        }
        return opening <= 0 || leaf.lcdClosing ? 2 : 1;
    }

    static void render(XiamenPsdBlocks.TileEntityXiamenPSDTop e, BlockState s,
                          MatrixStack m, VertexConsumerProvider out) {
        var world=e.getWorld();
        if(world==null) return;
        var door=e.getPos().down();
        var below=world.getBlockState(door);
        if(!below.isOf(XiamenObjects.shenzhenLcd)) return;
        var facing=s.get(Properties.HORIZONTAL_FACING);
        boolean left=below.get(IBlock.SIDE)==IBlock.EnumSide.LEFT;
        var origin=left?door:door.offset(facing.rotateYCounterclockwise());
        int mode=world.getBlockEntity(origin) instanceof XiamenPsdBlocks.TileEntityXiamenPSDDoor leaf
                ? mode(leaf) : 0;
        var screen=FuzhouService.sign("sz_lcd/"+mode,
                () -> ShenzhenDoorSigns.lcd(FuzhouDisplay.painter(),mode));
        float u=left?0:.5f;
        m.push();
        try {
            orient(m,facing);
            // Keep the original Shenzhen station panel, line strip and MTR door lamp.
            // Fit just under the current-station dot. Shears shift the entire fascia.
            float y=s.get(mtr.block.BlockPSDTop.PERSISTENT)==mtr.block.BlockPSDTop.EnumPersistent.NONE ? 1.55f : 9.05f;
            face(m,out,screen,0xffffff,left?12.05f:0,left?16:3.95f,y,y+1.53f,6.21f,u,u+.5f,0xf000f0);
        } finally { m.pop(); }
    }
}
