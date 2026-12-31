package dev.js.mtrheadlight.decor;

import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.math.Direction;
import java.util.List;

/** Cross-sections in tread coordinates. u runs to the right, t runs uphill. */
final class EscalatorCasing {
    private final List<BakedQuad> mesh;
    private final Sprite skin;
    private final Direction forward, right;
    private final boolean left;
    private final float shift;
    private final int bridge;
    private final boolean fromSlope, toSlope;

    EscalatorCasing(List<BakedQuad> mesh, Sprite skin, Direction forward, boolean left,
                    float shift, int bridge, boolean fromSlope, boolean toSlope) {
        this.mesh=mesh;
        this.skin=skin;
        this.forward=forward;
        this.right=forward.rotateYClockwise();
        this.left=left;
        this.shift=shift;
        this.bridge=bridge;
        this.fromSlope=fromSlope;
        this.toSlope=toSlope;
    }

    private record Point(float u, float y, float t) {}
    private record Edge(float t, float top, float foot, float bottom) {
        Point top(float u) { return new Point(u,top,t); }
        Point bottom(float u) { return new Point(u,bottom,foot); }
    }

    // A whole-height joint has a one-block case, a slab joint a half-block case.
    // Interpolate the thickness at quarter heights. Both neighbours evaluate the
    // same world-space edge even if their block origins are on different floors.
    private Edge edge(boolean front) {
        float t=front?1:0;
        float h=1+shift+(float)StationEscalator.lift(bridge,t);
        float depth=1-Math.abs(h-Math.round(h));
        boolean incline=front?toSlope:fromSlope;
        // MTR's rotated bottom extends three model units into the next cell.
        float lap=incline && h==1 ? 3f/16 : 0;
        return new Edge(t,h+(incline?(front?.5f:-.5f):0),t+lap,
                h-depth+lap-(!front && fromSlope?1:0));
    }

    void build(String section) {
        Edge a=edge(false), b=edge(true);
        face(Direction.DOWN,true,a.bottom(0),a.bottom(1),b.bottom(1),b.bottom(0));
        if(bridge==0 && fromSlope!=toSlope) {
            // Keep the underside on a straight line even when the MTR lap
            // moves one end by 3/16. The trim still turns at the midpoint.
            float blend=(.5f-a.foot)/(b.foot-a.foot);
            Edge mid=new Edge(.5f,1+shift,.5f,a.bottom+blend*(b.bottom-a.bottom));
            strip(a,mid);
            strip(mid,b);
        } else strip(a,b);
        if(section.startsWith("landing_")) {
            boolean front=section.equals("landing_top");
            Edge e=front?b:a;
            face(front?forward:forward.getOpposite(),false,e.top(0),e.top(1),e.bottom(1),e.bottom(0));
        }
    }

    private void strip(Edge a, Edge b) {
        float outer=left?0:1, inner=left?5f/16:11f/16;
        Direction out=left?right.getOpposite():right;
        face(out,false,a.top(outer),b.top(outer),b.bottom(outer),a.bottom(outer));
        face(out.getOpposite(),false,a.top(inner),b.top(inner),b.bottom(inner),a.bottom(inner));
        face(Direction.UP,false,a.top(outer),b.top(outer),b.top(inner),a.top(inner));
    }

    private void face(Direction normal, boolean floor, Point a, Point b, Point c, Point d) {
        Point[] points={a,b,c,d};
        float ux=b.u-a.u, uy=b.y-a.y, uz=a.t-b.t;
        float vx=d.u-a.u, vy=d.y-a.y, vz=a.t-d.t;
        float nx=uy*vz-uz*vy, ny=uz*vx-ux*vz, nz=ux*vy-uy*vx;
        float x=nx*right.getOffsetX()-nz*forward.getOffsetX();
        float z=nx*right.getOffsetZ()-nz*forward.getOffsetZ();
        boolean reverse=x*normal.getOffsetX()+ny*normal.getOffsetY()+z*normal.getOffsetZ()<0;
        float scale=(reverse?-127:127)/(float)Math.sqrt(x*x+ny*ny+z*z);
        int packed=(Math.round(x*scale)&255)|((Math.round(ny*scale)&255)<<8)|((Math.round(z*scale)&255)<<16);
        int[] data=new int[32];
        for(int i=0;i<4;i++) {
            int j=reverse?3-i:i;
            Point p=points[j];
            int k=i*8;
            data[k]=Float.floatToRawIntBits(.5f+(p.u-.5f)*right.getOffsetX()+(p.t-.5f)*forward.getOffsetX());
            data[k+1]=Float.floatToRawIntBits(p.y);
            data[k+2]=Float.floatToRawIntBits(.5f+(p.u-.5f)*right.getOffsetZ()+(p.t-.5f)*forward.getOffsetZ());
            data[k+3]=-1;
            data[k+4]=Float.floatToRawIntBits(skin.getFrameU((floor?7.5:0)+(j==1||j==2?3.995:.005)));
            data[k+5]=Float.floatToRawIntBits(skin.getFrameV((floor?5.25:2.375)+(j<2?.005:3.995)));
            data[k+7]=packed;
        }
        mesh.add(new BakedQuad(data,-1,normal,skin,true));
    }
}
