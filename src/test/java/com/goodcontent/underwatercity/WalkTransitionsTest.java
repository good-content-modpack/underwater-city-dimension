package com.goodcontent.underwatercity;

/** Pure movement constraints; native collision and chunk observations are not substituted. */
public final class WalkTransitionsTest {
    public static void main(String[] args) {
        var clear = (WalkTransitions.Segment) (a, ay, b, by) -> true;
        if (WalkTransitions.traversable(0, 1, y -> false, clear))
            throw new AssertionError("A full block is not a vanilla step without intermediate support");
        if (!WalkTransitions.traversable(0, 1, y -> y == .5, clear))
            throw new AssertionError("Two supported half steps should be considered");
        if (WalkTransitions.traversable(0, 1, y -> y == .5, (a, ay, b, by) -> by < .9))
            throw new AssertionError("Blocked second half of a climb must reject the whole edge");
        if (!WalkTransitions.traversable(0, .5, y -> false, clear) ||
                !WalkTransitions.traversable(1, 0, y -> false, clear) ||
                WalkTransitions.traversable(2, 0, y -> false, clear))
            throw new AssertionError("Small steps and bounded drops changed");
        System.out.println("Walk transition units: 4 passed");
    }
}
