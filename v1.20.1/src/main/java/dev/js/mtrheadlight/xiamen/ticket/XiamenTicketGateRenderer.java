package dev.js.mtrheadlight.xiamen.ticket;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import mtr.block.BlockTicketBarrier;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.World;

/**
 * 厦门、深圳、福州闸机及侧壳的方块实体渲染器。
 *
 * BRT 机箱根据通行状态切换指示灯，三辊总成独立绕斜轴旋转。
 * 厦门、福州和深圳的活动挡板在两端位置之间插值。
 *
 * <h2>侧壳为什么要多平移一格</h2>
 * <p>素材的侧壳是在<b>本体的局部坐标系</b>里做的（柜体在 {@code x -4..0}，也就是本体西边那一格）。
 * 侧壳是它自己那一格的方块实体，BER 的原点在它自己的西北下角，所以要把模型沿建模的 +x 挪回本体那一格
 * 才对得上：{@code matrices.translate(1, 0, 0)}，而且必须在<b>朝向旋转之后</b>再挪 ——
 * 旋转是绕本格中心转的，先挪后转等于绕另一格的中心转，四个朝向里只有一个碰巧对。
 * 挪完之后（{@code R(x̂) = -sideOf(facing)}）两个柜体贴着脸，挡杆正好落在两条柜子中间。
 *
 * <h2>状态从哪读</h2>
 * <p>从世界里的 {@code BlockState} 现读（不是方块实体里缓存的那份）：
 * {@code onEntityCollision} 里 {@code setBlockState(OPEN=…)} 之后，同一个 tick 内就会重画，
 * 门立刻动，不会晚一帧或者卡在旧状态。
 *
 * <h2>朝向</h2>
 * <p>完全照抄原来 blockstate 里的映射（{@code facing=north → y=0, east → 90, south → 180, west → 270}，
 * 与 MTR 自己的 {@code ticket_barrier_entrance_1.json} 一模一样），
 * 也就是 {@code y = FACING.getOpposite().asRotation()}。原版的 {@code "y": n} 等价于绕方块中心
 * <b>转 -n 度</b>（右手定则），所以这里是 {@code rotationDegrees(-y)}。侧壳用同一个映射（同向）。
 *
 * <h2>渲染层</h2>
 * <p>{@code RenderLayer.getEntityCutout(texture)}：贴图直绑、不进方块图集
 * （方块模型已经是一份 {@code {"elements": []}} 的空模型，图集里没有这些图），
 * alpha &lt; 0.1 的像素裁掉，硬边、不混合。
 *
 * <p><b>为什么是 {@code cutout} 而不是 {@code cutoutNoCull}</b>：素材里有若干「零厚度卡片」元素，
 * 它们把六个面都写上了 —— 其中不少元素<b>正反两面用的是不同的 uv 区域</b>。这些面共面，
 * 一旦关掉背面剔除，两张都会画进去，{@code GL_LEQUAL} 下后画的那张必胜，于是<b>两面都显示同一张图</b>；
 * 开着背面剔除时从哪边看就只画哪一面，与 Blockbench / 原版模型渲染这份 JSON 的效果一致。
 */
public class XiamenTicketGateRenderer implements BlockEntityRenderer<XiamenTicketGateBlockEntity> {

    @Override
    public boolean rendersOutsideBoundingBox(final XiamenTicketGateBlockEntity entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final XiamenTicketGateBlockEntity entity, final net.minecraft.util.math.Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    public XiamenTicketGateRenderer(final BlockEntityRendererFactory.Context context) {
    }

    @Override
    public void render(final XiamenTicketGateBlockEntity entity, final float tickDelta,
                       final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                       final int light, final int overlay) {
        final World world = entity.getWorld();
        final BlockState state = world != null ? world.getBlockState(entity.getPos()) : entity.getCachedState();

        final boolean wide=state.getBlock() instanceof WideTicketGate;
        final String modelName;
        float swing=-1;
        String swingStyle=null;
        float tripodAngle=-1;
        String fan=null;
        float extension=0;
        final boolean side;
        if (state.getBlock() instanceof XiamenTicketGate gate) {
            final boolean open = state.contains(BlockTicketBarrier.OPEN) && state.get(BlockTicketBarrier.OPEN).isOpen();
            if ("fuzhou_glass_barrier".equals(gate.rawModel()) || XiamenTicketGates.MODERN.equals(gate.rawModel())) {
                swingStyle=gate.rawModel();
                swing=world==null ? (open?90:0) : entity.swingAngle(open,world.getTime()+(double)tickDelta);
                modelName=swingStyle+(wide && swingStyle.equals("fuzhou_glass_barrier")?"_wide_frame":"_frame");
            } else if ("ticket_barrier".equals(gate.rawModel()) || XiamenTicketGates.BRT_FAN.equals(gate.rawModel())) {
                // The two housings differ only in the signal. The mechanism is drawn separately.
                fan=gate.rawModel();
                extension=world==null ? (open ? 0 : 1) : entity.fanExtension(open,world.getTime()+(double)tickDelta);
                modelName=fan+(open?"_open":"_closed");
            } else if (world != null && ("fuzhou_barrier".equals(gate.rawModel())
                    || "shenzhen_barrier".equals(gate.rawModel()))) {
                extension = 1 - entity.swingAngle(open,world.getTime()+(double)tickDelta)/90f;
                // Static endpoints are already baked, only moving blades need matrix transforms.
                if (wide || extension > 0 && extension < 1) {
                    fan=gate.rawModel();
                    modelName=fan+"_frame";
                } else modelName=gate.rawModel()+(extension<=0?"_open":"_closed");
            } else {
                if ("brt_barrier".equals(gate.rawModel())) {
                    tripodAngle = world == null ? 0 : entity.tripodAngle(open,world.getTime()+(double)tickDelta);
                }
                modelName = gate.rawModel() + (open ? "_open" : "_closed");
            }
            side = false;
        } else if (state.getBlock() instanceof XiamenTicketGateSide sideBlock) {
            modelName = sideBlock.rawModel();
            side = true;
        } else {
            return;
        }

        final RawMesh mesh = RawModelJson.get(RawModelJson.id(modelName));
        if (mesh == null) {
            return;
        }

        final VertexConsumer consumer = vertexConsumers.getBuffer(RawModelRenderer.cutoutLayer(mesh));

        matrices.push();
        // 绕方块中心（x=0.5, z=0.5）转，和原版 blockstate 的 "y" 完全同一个轴。
        matrices.translate(0.5D, 0.0D, 0.5D);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-rotationOf(state)));
        // Preserve the 12/16 lane and its pivot centre. Scale both the shell and mechanisms.
        matrices.scale(1,1.125f,1.14f);
        matrices.translate(-0.5D, 0.0D, -0.5D);
        if (side) {
            // 侧壳的素材是在本体坐标系里做的（本地 x -4..0）：沿建模 +x 挪一格回到本体那格。
            matrices.translate(1.0D, 0.0D, 0.0D);
        }
        RawModelRenderer.render(matrices, consumer, mesh, light, overlay);
        if (entity instanceof ModernGateEntity modern) {
            var cap=RawModelJson.get(RawModelJson.id(XiamenTicketGates.MODERN+(side?"_side_cap":"_cap")));
            int rgb=capColor(modern,world);
            if (cap!=null) RawModelRenderer.render(matrices,consumer,cap,light,overlay,false,
                    (rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f);
        }
        if(wide){
            String left=((WideTicketGate)state.getBlock()).rawModel()+"_side";
            var shell=RawModelJson.get(RawModelJson.id(left));
            matrices.push();matrices.translate(-.75,0,0);
            if(shell!=null)RawModelRenderer.render(matrices,vertexConsumers.getBuffer(RawModelRenderer.cutoutLayer(shell)),shell,light,overlay);
            if(entity instanceof ModernGateEntity modern){
                var cap=RawModelJson.get(RawModelJson.id(left+"_cap"));int rgb=capColor(modern,world);
                if(cap!=null)RawModelRenderer.render(matrices,vertexConsumers.getBuffer(RawModelRenderer.cutoutLayer(cap)),cap,light,overlay,false,(rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f);
            }
            signal(matrices,vertexConsumers,left,true,true);matrices.pop();
        }
        // The lane direction is fixed. OPEN describes only the moving barrier.
        boolean passing=!side;
        if(side && world!=null) {
            var f=state.get(net.minecraft.block.HorizontalFacingBlock.FACING);
            var adjacent=world.getBlockState(entity.getPos().offset(XiamenTicketGateSide.mainOf(f)));
            passing=adjacent.getBlock() instanceof XiamenTicketGate main && modelName.equals(main.rawModel()+"_side")
                    && adjacent.get(net.minecraft.block.HorizontalFacingBlock.FACING)==f;
        }
        signal(matrices,vertexConsumers,modelName,side,passing);
        // Reacquire after drawing the light on another layer. Widen only the moving parts.
        var blades=vertexConsumers.getBuffer(RawModelRenderer.cutoutLayer(mesh));
        if (tripodAngle>=0) {
            tripod(matrices,vertexConsumers,tripodAngle,light,overlay);
        } else if (wide && fan!=null) {
            wideWings(matrices,vertexConsumers,extension,fan,light,overlay);
        } else if (fan!=null) {
            boolean xm="ticket_barrier".equals(fan) || XiamenTicketGates.BRT_FAN.equals(fan);
            // Leave the folded leading edge just outside the 0.2 px casing lip.
            float outer=xm?3.5f+14f*extension:17.5f*extension;
            float inner=xm?4.75f+29.8f*extension:34f*extension;
            drawFan(matrices, blades, RawModelJson.get(RawModelJson.id(fan+"_outer")), outer, light, overlay);
            drawFan(matrices, blades, RawModelJson.get(RawModelJson.id(fan+"_inner")), inner, light, overlay);
        } else if (swing>=0) {
            swing(matrices,blades,swingStyle,wide,true,swing,light,overlay);
            swing(matrices,blades,swingStyle,wide,false,-swing,light,overlay);
        }
        matrices.pop();
    }

    private static final net.minecraft.util.Identifier GO=new net.minecraft.util.Identifier("mtrlte","textures/block/gate_pass.png");
    private static final net.minecraft.util.Identifier STOP=new net.minecraft.util.Identifier("mtrlte","textures/block/gate_stop.png");
    private static void signal(MatrixStack m,VertexConsumerProvider out,String name,boolean side,boolean open) {
        boolean old=name.startsWith("ticket_"),fan=name.startsWith("brt_fan_"),brt=name.startsWith("brt_barrier"),modern=name.startsWith("xiamen_l46");
        float y=old?6.805f:fan?5.575f:brt?7.41f:modern?7.72f:name.startsWith("shenzhen")?8.365f:7.065f;
        float z=old?18.795f:brt?18.438f:fan?18.67f:modern?18.72f:18.758f;
        float w=old?1.12f:fan?1.4f:brt?.755f:1.31f,h=old?1.21f:brt?.95f:modern||fan?1.29f:1.19f;
        m.push();m.scale(1/16f,1/16f,1/16f);m.translate(side?-2:14,0,0);
        if(old) {m.translate(0,10.41,17.33);m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(11.5f));m.translate(0,-10.41,-17.33);}
        var buffer=out.getBuffer(net.minecraft.client.render.RenderLayer.getEntityCutoutNoCull(open?GO:STOP));
        var pose=m.peek();
        for(int i=0;i<4;i++) {
            int u=i==1||i==2?1:0,v=i<2?1:0;
            buffer.vertex(pose.getPositionMatrix(),u==1?w:-w,y+(v==1?-h:h),z).color(255,255,255,255).texture(u,v)
                    .overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(0xf000f0).normal(pose.getNormalMatrix(),0,0,1).next();
        }
        m.pop();
    }

    private static int capColor(ModernGateEntity gate,World world) {
        var c=gate.colorConfig();
        if (world==null || c.colorSource()==2) return c.custom();
        long tick=world.getTime();
        if (gate.refreshAt>tick && gate.refreshAt<=tick+24) return gate.cachedRgb;
        gate.refreshAt=tick+20+(gate.getPos().asLong()&3);
        int rgb=0;
        if (c.colorSource()==1) {
            if (c.lineId()!=0) {
                rgb=c.line();
                for (var route:mtr.client.ClientData.ROUTES) if (!route.isHidden && route.id==c.lineId()) { rgb=route.color; break; }
            } else rgb=dev.js.mtrheadlight.pole.PoleColors.resolveLine(world,gate.getPos());
        } else if (c.stationId()!=0) {
            rgb=c.stationColor();
            for (var station:mtr.client.ClientData.STATIONS) if (station.id==c.stationId() && (station.color&0xffffff)!=0) { rgb=station.color; break; }
        } else rgb=dev.js.mtrheadlight.pole.PoleColors.resolve(world,gate.getPos());
        return gate.cachedRgb=rgb==0?c.custom():rgb;
    }

    // The three nested sectors in tools/station/service.cjs share one lower pivot per cabinet.
    // The arc widens on extension to meet at the centre of the 24-unit lane.
    private static void wideWings(MatrixStack m,VertexConsumerProvider out,float extension,String style,int light,int overlay){
        boolean sz=style.equals("shenzhen_barrier"),fz=style.equals("fuzhou_barrier");
        for(int i=0;i<3;i++){
            var panel=RawModelJson.get(RawModelJson.id("xm_wide_wing_"+i));if(panel==null)continue;
            var vc=out.getBuffer(RawModelRenderer.cutoutLayer(panel));
            for(int side=0;side<2;side++){
                m.push();m.translate(side==0?-.75:.75,1.25/16,.5);
                if(side==1)m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
                m.scale(1+.185f*extension,1,1);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-18*(i+1)*extension));
                RawModelRenderer.render(m,vc,panel,light,overlay,false,sz?.96f:1,fz?.76f:1,sz||fz?1:.8f);
                m.pop();
            }
        }
    }

    private static void drawFan(MatrixStack matrices, VertexConsumer consumer, RawMesh blade,
                                float degrees, int light, int overlay) {
        if (blade == null) return;
        for (int side=0; side<2; side++) {
            matrices.push();
            matrices.translate(side*.75, 3.1/16, .5);
            if (side==1) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-degrees));
            matrices.translate(0, -3.1/16, -.5);
            RawModelRenderer.render(matrices,consumer,blade,light,overlay);
            matrices.pop();
        }
    }

    private static void swing(MatrixStack matrices,VertexConsumer consumer,String style,boolean wide,boolean left,float angle,int light,int overlay) {
        var wing=RawModelJson.get(RawModelJson.id(style+(left?"_left":"_right")));
        if (wing==null) return;
        matrices.push();
        double inset=XiamenTicketGates.MODERN.equals(style)?.27/16:0;
        double x=left?inset:.75-inset;
        matrices.translate(x-(wide&&left?.75:0),0,.5);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(angle));
        if(wide)matrices.scale((float)((.75-inset)/(.375-inset)),1,1);
        matrices.translate(-x,0,-.5);
        RawModelRenderer.render(matrices,consumer,wing,light,overlay);
        matrices.pop();
    }

    private static final net.minecraft.util.Identifier ROTOR = RawModelJson.id("brt_barrier_rotor");

    // Tripod spindle lies along (1,1,0). A negative turn carries the top bar towards -Z.
    private static void tripod(MatrixStack matrices, VertexConsumerProvider out, float degrees, int light, int overlay) {
        RawMesh rotor = RawModelJson.get(ROTOR);
        if (rotor == null) return;
        matrices.push();
        matrices.translate(11.47/16,12.85/16,.5);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-degrees));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-45));
        matrices.translate(-11.47/16,-12.85/16,-.5);
        RawModelRenderer.render(matrices,out.getBuffer(RawModelRenderer.cutoutLayer(rotor)),rotor,light,overlay);
        matrices.pop();
    }

    private static int rotationOf(final BlockState state) {
        final Property<Direction> facing = net.minecraft.block.HorizontalFacingBlock.FACING;
        if (!state.contains(facing)) {
            return 0;
        }
        return (int) state.get(facing).getOpposite().asRotation();
    }
}
