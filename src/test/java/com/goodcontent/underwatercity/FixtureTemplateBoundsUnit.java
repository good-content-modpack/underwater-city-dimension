package com.goodcontent.underwatercity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Position transforms only: no level, ticket, chunk access or GameTest launch. */
public final class FixtureTemplateBoundsUnit {
    public static void main(String[] args) {
        BlockPos origin=new BlockPos(16,3,-17);
        BlockPos other=StructureTemplate.transform(new BlockPos(34,5,33),Mirror.NONE,Rotation.CLOCKWISE_90,BlockPos.ZERO).offset(origin);
        var bounds=FixturePlacement.TemplateBounds.fromCorners(origin,other);
        require(other.getX()<origin.getX(),"real quarter-turn reverses the X corners");
        require(bounds.min().equals(new BlockPos(-17,3,-17))&&bounds.max().equals(new BlockPos(16,8,17)),"normalize each axis independently");
        require((bounds.min().getX()>>4)==-2&&(bounds.max().getX()>>4)==1
                &&(bounds.min().getZ()>>4)==-2&&(bounds.max().getZ()>>4)==1,"signed chunk bounds");
        require(bounds.contains(origin)&&bounds.contains(other)&&bounds.contains(new BlockPos(-1,6,0)),"closed fixture bounds");
        require(!bounds.contains(new BlockPos(-18,6,0))&&!bounds.contains(new BlockPos(-1,9,0)),"protect adjoining cells");
        require(bounds.equals(FixturePlacement.TemplateBounds.fromCorners(other,origin)),"order independent");
        System.out.println("Fixture rotated-corner bounds unit passed");
    }
    private static void require(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
}
