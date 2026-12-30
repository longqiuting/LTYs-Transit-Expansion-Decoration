package dev.js.mtrheadlight.xiamen.ticket;

import dev.js.mtrheadlight.machine.*;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;

/** Only the sloping end caps are configurable. Ticket mode and animation are independent. */
public final class ModernGateEntity extends XiamenTicketGateBlockEntity {
    private static final MachineConfig DEFAULT = new MachineConfig(0,0,0xec4949,0,0,"",0,0,0,MachineConfig.CAP_COLOR);
    private MachineConfig cap=DEFAULT;
    long refreshAt;
    int cachedRgb;

    ModernGateEntity(BlockPos pos,BlockState state) { super(pos,state); }

    static boolean matches(BlockState s) {
        return s!=null && (s.getBlock() instanceof XiamenTicketGate gate && XiamenTicketGates.MODERN.equals(gate.rawModel())
                || s.getBlock() instanceof XiamenTicketGateSide side && (XiamenTicketGates.MODERN+"_side").equals(side.rawModel()));
    }

    private static MachineConfig appearance(MachineConfig c) {
        return DEFAULT.withAppearance(c.colorSource(),c.custom(),c.line(),c.stationId(),c.stationColor(),c.lineId());
    }
    /** Resolve selections against the current dimension. Only a custom colour is supplied directly. */
    public void saveColor(MachineConfig c) {
        if (world==null || world.isClient || !matches(getCachedState()) || c.colorSource()<0 || c.colorSource()>2) return;
        long station=c.stationId(),line=c.lineId();
        int stationRgb=0,lineRgb=0;
        if (station!=0 || line!=0) {
            var data=mtr.data.RailwayData.getInstance(world);
            if (data==null) return;
            if (station!=0) for (var st:data.stations) if (st!=null && st.id==station) {
                stationRgb=st.color&0xFFFFFF;
                if (stationRgb==0) stationRgb=dev.js.mtrheadlight.pole.PoleColors.routeColor(data.routes,data.dataCache,st);
                break;
            }
            if (line!=0) for (var route:data.routes) if (route!=null && !route.isHidden && route.id==line) {
                lineRgb=route.color&0xFFFFFF;
                break;
            }
            if (station!=0 && stationRgb==0 && c.colorSource()==0 || line!=0 && lineRgb==0 && c.colorSource()==1) return;
        }
        setColor(DEFAULT.withAppearance(c.colorSource(),c.custom(),lineRgb,
                stationRgb==0?0:station,stationRgb,lineRgb==0?0:line));
    }

    MachineConfig colorConfig() { return cap; }
    @Override public boolean machineConfigured() { return cap!=DEFAULT; }
    private void setColor(MachineConfig config) {
        cap=appearance(config);
        refreshAt=0;
        markDirty();
        if (world!=null && !world.isClient) world.updateListeners(pos,getCachedState(),getCachedState(),3);
    }
    @Override public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        cap=nbt.contains("GateCap") ? appearance(MachineConfig.fromNbt(nbt.getCompound("GateCap"),MachineConfig.CAP_COLOR)) : DEFAULT;
        refreshAt=0;
    }
    @Override public void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        if (cap!=DEFAULT) nbt.put("GateCap",cap.toNbt());
    }
}
