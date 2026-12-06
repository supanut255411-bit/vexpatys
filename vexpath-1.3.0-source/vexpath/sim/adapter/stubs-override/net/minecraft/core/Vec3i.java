package net.minecraft.core; public class Vec3i { public final int x,y,z; public Vec3i(int x,int y,int z){this.x=x;this.y=y;this.z=z;}
 public double distSqr(Vec3i o){double dx=x-o.x,dy=y-o.y,dz=z-o.z;return dx*dx+dy*dy+dz*dz;} public int getX(){return x;} }
