package net.mehvahdjukaar.moonlight.api.util;


import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Ambient wind at a pos. gets called on both sides every tick so keep it cheap
 * length goes roughly from 0 to 1, 1 being a strong storm. should be zero indoors
 */
public interface IWindProvider {

    IWindProvider NONE = (level, pos) -> Vec3.ZERO;


    Vec3 getWind(Level level, Vec3 pos);
}
