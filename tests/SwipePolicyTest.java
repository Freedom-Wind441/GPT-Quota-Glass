package com.shwan.quotaglass;

public class SwipePolicyTest {
    static void check(boolean b) {
        if (!b)
            throw new AssertionError();
    }

    public static void main(String[] args) {
        check(!SwipePolicy.horizontal(20, 80, 8));
        check(!SwipePolicy.horizontal(80, 75, 8));
        check(SwipePolicy.horizontal(-90, 10, 8));
        check(!SwipePolicy.advance(15, 1000, 400, 1, true, false));
        check(SwipePolicy.advance(-90, -100, 400, 1, true, false));
        check(SwipePolicy.advance(-30, -900, 400, 1, true, false));
        check(!SwipePolicy.advance(-30, 900, 400, 1, true, false));
        check(!SwipePolicy.advance(-200, -900, 400, 1, false, false));
        check(!SwipePolicy.advance(-200, -900, 400, 1, true, true));
        System.out.println(
                "PASS swipe policy: vertical/diagonal rejection, distance/fling, velocity direction, boundary, cancel");
    }
}
