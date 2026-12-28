package com.goodcontent.underwatercity;

import java.util.function.DoublePredicate;

/** A rise above vanilla step height needs an intermediate supported step, not just a clear endpoint. */
final class WalkTransitions {
    private WalkTransitions() {}

    @FunctionalInterface interface Segment {
        boolean clear(double startT, double startY, double endT, double endY);
    }

    static boolean traversable(double startY, double endY, DoublePredicate midpointSupport, Segment segment) {
        double rise = endY - startY;
        if (rise <= .6) return rise >= -1 && segment.clear(0, startY, 1, endY);
        double middle = startY + .5;
        return endY - middle <= .6 && midpointSupport.test(middle) &&
                segment.clear(0, startY, .5, middle) && segment.clear(.5, middle, 1, endY);
    }
}
