package com.goodcontent.underwatercity.planning;

import java.util.*;

/** Frozen review corpus chosen before architectural tuning. No seed is discarded on failure. */
public final class GenerationSeeds {
    private GenerationSeeds() {}
    public static final List<Long> SHOWCASE=List.of(0L,1L,7L,42L,7182L,8675309L,-1L,-7182L);
    public static List<Long> all() {
        List<Long> all=new ArrayList<>(SHOWCASE);
        SplittableRandom random=new SplittableRandom(0x4142595353414cL);
        for(int i=0;i<32;i++) all.add(random.nextLong());
        return List.copyOf(all);
    }
}
