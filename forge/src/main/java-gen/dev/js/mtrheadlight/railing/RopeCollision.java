package dev.js.mtrheadlight.railing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class RopeCollision {
   public static final double HALF_HEIGHT = 0.0375D;
   public static final double THICKNESS = 0.0625D;
   public static final double HALF_THICKNESS = 0.03125D;
   private static final int MIN_SEGMENTS = 4;
   private static final int MAX_SEGMENTS = 64;
   private static final double SEGMENTS_PER_BLOCK = 4.0D;
   private static final int GRID = 32;
   private static final double AREA_EPS = 1.0E-12D;

   private RopeCollision() {
   }

   public static Map<BlockPos, VoxelShape> cellsAlong(Vec3 from, Vec3 to, double sag) {
      Map<BlockPos, VoxelShape> out = new HashMap();
      if (from != null && to != null) {
         double straight = from.distanceTo(to);
         if (straight < 1.0E-4D) {
            return out;
         } else {
            addRope(out, from, to, Math.max(0.0D, sag), straight);
            return out;
         }
      } else {
         return out;
      }
   }

   public static float[] toBoxes(VoxelShape shape) {
      if (shape != null && !shape.isEmpty()) {
         List<AABB> boxes = shape.toAabbs();
         float[] out = new float[boxes.size() * 6];
         int i = 0;

         for(AABB box : boxes) {
            out[i++] = (float)box.minX;
            out[i++] = (float)box.minY;
            out[i++] = (float)box.minZ;
            out[i++] = (float)box.maxX;
            out[i++] = (float)box.maxY;
            out[i++] = (float)box.maxZ;
         }

         return out;
      } else {
         return new float[0];
      }
   }

   public static VoxelShape fromBoxes(float[] boxes) {
      if (boxes != null && boxes.length >= 6) {
         VoxelShape shape = Shapes.empty();

         for(int i = 0; i + 5 < boxes.length; i += 6) {
            shape = Shapes.or(shape, Shapes.box((double)boxes[i], (double)boxes[i + 1], (double)boxes[i + 2], (double)boxes[i + 3], (double)boxes[i + 4], (double)boxes[i + 5]));
         }

         return shape;
      } else {
         return Shapes.empty();
      }
   }

   private static Vec3 point(Vec3 from, Vec3 to, double sag, double t) {
      double c = Math.max(0.0D, Math.min(1.0D, t));
      Vec3 p = from.add(to.subtract(from).scale(c));
      if (sag > 0.0D) {
         p = p.add(0.0D, -sag * 4.0D * c * (1.0D - c), 0.0D);
      }

      return p;
   }

   private static void addRope(Map<BlockPos, VoxelShape> out, Vec3 from, Vec3 to, double sag, double straight) {
      int segments = Math.max(4, Math.min(64, (int)Math.ceil(straight * 4.0D)));
      Map<BlockPos, List<RopeCollision.Footprint>> cells = new HashMap();
      Vec3 prev = point(from, to, sag, 0.0D);

      for(int i = 1; i <= segments; ++i) {
         Vec3 cur = point(from, to, sag, (double)i / (double)segments);
         addSegment(cells, prev, cur);
         prev = cur;
      }

      for(Entry<BlockPos, List<RopeCollision.Footprint>> entry : cells.entrySet()) {
         List<RopeCollision.Box4> boxes = outlineBoxes((List)entry.getValue());
         if (!boxes.isEmpty()) {
            VoxelShape shape = Shapes.empty();

            for(RopeCollision.Box4 box : boxes) {
               shape = Shapes.or(shape, Shapes.box(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
            }

            if (!shape.isEmpty()) {
               out.put((BlockPos)entry.getKey(), shape);
            }
         }
      }

   }

   private static void addSegment(Map<BlockPos, List<RopeCollision.Footprint>> cells, Vec3 a, Vec3 b) {
      double hdx = b.x - a.x;
      double hdz = b.z - a.z;
      double hlen = Math.sqrt(hdx * hdx + hdz * hdz);
      double ux;
      double uz;
      if (hlen < 1.0E-9D) {
         ux = 1.0D;
         uz = 0.0D;
      } else {
         ux = hdx / hlen;
         uz = hdz / hlen;
      }

      double halfW = hlen * 0.5D + 0.03125D;
      double halfD = 0.03125D;
      double cx = (a.x + b.x) * 0.5D;
      double cz = (a.z + b.z) * 0.5D;
      double y0 = Math.min(a.y, b.y) - 0.0375D;
      double y1 = Math.max(a.y, b.y) + 0.0375D;
      if (!(y1 <= y0 + 1.0E-9D)) {
         double nx = -uz;
         double[] px = new double[4];
         double[] pz = new double[4];
         px[0] = cx - ux * halfW - nx * 0.03125D;
         pz[0] = cz - uz * halfW - ux * 0.03125D;
         px[1] = cx + ux * halfW - nx * 0.03125D;
         pz[1] = cz + uz * halfW - ux * 0.03125D;
         px[2] = cx + ux * halfW + nx * 0.03125D;
         pz[2] = cz + uz * halfW + ux * 0.03125D;
         px[3] = cx - ux * halfW + nx * 0.03125D;
         pz[3] = cz - uz * halfW + ux * 0.03125D;
         double minX = px[0];
         double maxX = px[0];
         double minZ = pz[0];
         double maxZ = pz[0];

         for(int i = 1; i < 4; ++i) {
            minX = Math.min(minX, px[i]);
            maxX = Math.max(maxX, px[i]);
            minZ = Math.min(minZ, pz[i]);
            maxZ = Math.max(maxZ, pz[i]);
         }

         if (Double.isFinite(minX + maxX + minZ + maxZ + y0 + y1) && !(maxX - minX > 4096.0D) && !(maxZ - minZ > 4096.0D) && !(y1 - y0 > 4096.0D)) {
            int bx0 = (int)Math.floor(minX);
            int bx1 = (int)Math.floor(maxX);
            int bz0 = (int)Math.floor(minZ);
            int bz1 = (int)Math.floor(maxZ);
            int by0 = (int)Math.floor(y0);
            int by1 = (int)Math.ceil(y1) - 1;

            for(int by = by0; by <= by1; ++by) {
               double ly0 = Math.max(0.0D, y0 - (double)by);
               double ly1 = Math.min(1.0D, y1 - (double)by);
               if (!(ly1 <= ly0 + 1.0E-9D)) {
                  for(int bz = bz0; bz <= bz1; ++bz) {
                     for(int bx = bx0; bx <= bx1; ++bx) {
                        double[] local = new double[8];

                        for(int i = 0; i < 4; ++i) {
                           local[i * 2] = px[i] - (double)bx;
                           local[i * 2 + 1] = pz[i] - (double)bz;
                        }

                        local = clipRect(local, 0.0D, 0.0D, 1.0D, 1.0D);
                        if (local != null && !(area2(local) <= 1.0E-12D)) {
                           clampLocal(local);
                           BlockPos cell = new BlockPos(bx, by, bz);
                           ((List)cells.computeIfAbsent(cell, (k) -> new ArrayList())).add(new RopeCollision.Footprint(local, ly0, ly1));
                        }
                     }
                  }
               }
            }

         }
      }
   }

   private static List<RopeCollision.Box4> outlineBoxes(List<RopeCollision.Footprint> volumes) {
      List<RopeCollision.Box4> result = new ArrayList();
      TreeSet<Double> heights = new TreeSet();

      for(RopeCollision.Footprint p : volumes) {
         heights.add(p.minY);
         heights.add(p.maxY);
      }

      Double[] levels = (Double[])heights.toArray(new Double[0]);

      for(int h = 0; h + 1 < levels.length; ++h) {
         boolean[][] occupied = new boolean[32][32];

         for(RopeCollision.Footprint p : volumes) {
            if (!(p.minY > levels[h]) && !(p.maxY < levels[h + 1])) {
               double pminX = Double.POSITIVE_INFINITY;
               double pmaxX = Double.NEGATIVE_INFINITY;
               double pminZ = Double.POSITIVE_INFINITY;
               double pmaxZ = Double.NEGATIVE_INFINITY;

               for(int i = 0; i < p.poly.length; i += 2) {
                  pminX = Math.min(pminX, p.poly[i]);
                  pmaxX = Math.max(pmaxX, p.poly[i]);
                  pminZ = Math.min(pminZ, p.poly[i + 1]);
                  pmaxZ = Math.max(pmaxZ, p.poly[i + 1]);
               }

               int x0 = Math.max(0, (int)Math.floor(pminX * 32.0D));
               int x1 = Math.min(31, (int)Math.floor(pmaxX * 32.0D));
               int z0 = Math.max(0, (int)Math.floor(pminZ * 32.0D));
               int z1 = Math.min(31, (int)Math.floor(pmaxZ * 32.0D));

               for(int z = z0; z <= z1; ++z) {
                  for(int x = x0; x <= x1; ++x) {
                     if (!occupied[z][x]) {
                        double[] clipped = clipRect(p.poly, (double)x / 32.0D, (double)z / 32.0D, (double)(x + 1) / 32.0D, (double)(z + 1) / 32.0D);
                        if (clipped != null && area2(clipped) > 1.0E-12D) {
                           occupied[z][x] = true;
                        }
                     }
                  }
               }
            }
         }

         for(int z = 0; z < 32; ++z) {
            int x = 0;

            while(x < 32) {
               if (!occupied[z][x]) {
                  ++x;
               } else {
                  int end;
                  for(end = x + 1; end < 32 && occupied[z][end]; ++end) {
                  }

                  int back;
                  label122:
                  for(back = z + 1; back < 32; ++back) {
                     for(int xx = x; xx < end; ++xx) {
                        if (!occupied[back][xx]) {
                           break label122;
                        }
                     }
                  }

                  result.add(new RopeCollision.Box4((double)x / 32.0D, levels[h], (double)z / 32.0D, (double)end / 32.0D, levels[h + 1], (double)back / 32.0D));

                  for(int zz = z; zz < back; ++zz) {
                     for(int xx = x; xx < end; ++xx) {
                        occupied[zz][xx] = false;
                     }
                  }

                  x = end;
               }
            }
         }
      }

      return result;
   }

   private static double[] clipRect(double[] poly, double minX, double minZ, double maxX, double maxZ) {
      double[] p = cut(poly, 0, minX, true);
      if (p == null) {
         return null;
      } else {
         p = cut(p, 0, maxX, false);
         if (p == null) {
            return null;
         } else {
            p = cut(p, 1, minZ, true);
            return p == null ? null : cut(p, 1, maxZ, false);
         }
      }
   }

   private static double[] cut(double[] poly, int axis, double bound, boolean greater) {
      int n = poly.length / 2;
      if (n == 0) {
         return null;
      } else {
         double[] out = new double[poly.length + 8];
         int m = 0;
         double prevX = poly[(n - 1) * 2];
         double prevZ = poly[(n - 1) * 2 + 1];
         double prevV = axis == 0 ? prevX : prevZ;
         boolean prevIn = greater ? prevV >= bound : prevV <= bound;

         for(int i = 0; i < n; ++i) {
            double curX = poly[i * 2];
            double curZ = poly[i * 2 + 1];
            double curV = axis == 0 ? curX : curZ;
            boolean curIn = greater ? curV >= bound : curV <= bound;
            if (prevIn != curIn) {
               double t = (bound - prevV) / (curV - prevV);
               if (m * 2 + 2 > out.length) {
                  return null;
               }

               out[m * 2] = prevX + (curX - prevX) * t;
               out[m * 2 + 1] = prevZ + (curZ - prevZ) * t;
               ++m;
            }

            if (curIn) {
               if (m * 2 + 2 > out.length) {
                  return null;
               }

               out[m * 2] = curX;
               out[m * 2 + 1] = curZ;
               ++m;
            }

            prevX = curX;
            prevZ = curZ;
            prevV = curV;
            prevIn = curIn;
         }

         if (m < 3) {
            return null;
         } else {
            double[] res = new double[m * 2];
            System.arraycopy(out, 0, res, 0, m * 2);
            return res;
         }
      }
   }

   private static double area2(double[] poly) {
      int n = poly.length / 2;
      double sum = 0.0D;

      for(int i = 0; i < n; ++i) {
         int j = (i + 1) % n;
         double xi = poly[i * 2];
         double zi = poly[i * 2 + 1];
         double xj = poly[j * 2];
         double zj = poly[j * 2 + 1];
         sum += xi * zj - xj * zi;
      }

      return Math.abs(sum) * 0.5D;
   }

   private static void clampLocal(double[] poly) {
      for(int i = 0; i < poly.length; ++i) {
         double v = poly[i];
         if (v < 0.0D) {
            poly[i] = 0.0D;
         } else if (v > 1.0D) {
            poly[i] = 1.0D;
         }
      }

   }

   private static final class Box4 {
      final double minX;
      final double minY;
      final double minZ;
      final double maxX;
      final double maxY;
      final double maxZ;

      Box4(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
         this.minX = minX;
         this.minY = minY;
         this.minZ = minZ;
         this.maxX = maxX;
         this.maxY = maxY;
         this.maxZ = maxZ;
      }
   }

   private static final class Footprint {
      final double[] poly;
      final double minY;
      final double maxY;

      Footprint(double[] poly, double minY, double maxY) {
         this.poly = poly;
         this.minY = minY;
         this.maxY = maxY;
      }
   }
}
