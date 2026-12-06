package net.minecraft.world.entity; import java.util.UUID; import net.minecraft.world.level.Level; import net.minecraft.world.phys.Vec3;
public class Entity { public double px,py,pz; public UUID uuid=UUID.randomUUID(); public Level lvl; public boolean ground=true; public float yRot,xRot; public Vec3 dm=new Vec3(0,0,0);
 public double getX(){return px;} public double getY(){return py;} public double getZ(){return pz;} public UUID getUUID(){return uuid;}
 public Level level(){return lvl;} public boolean onGround(){return ground;} public float distanceTo(Entity e){return (float)Math.sqrt(Math.pow(px-e.px,2)+Math.pow(py-e.py,2)+Math.pow(pz-e.pz,2));}
 public Vec3 getDeltaMovement(){return dm;}
 public boolean sprinting; public void setSprinting(boolean b){sprinting=b;} public boolean isSprinting(){return sprinting;}
 public float getYRot(){return yRot;} public void setXRot(float f){xRot=f;} public float getXRot(){return xRot;} }
