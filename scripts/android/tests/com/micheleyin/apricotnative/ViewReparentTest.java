package com.micheleyin.apricotnative;

/** JDK-only checks for toolbar button reparent before Build chrome swap (#32). */
public final class ViewReparentTest {
    public static void main(String[] args) {
        check(!ViewReparent.needsDetach(false), "orphan needs no detach");
        check(ViewReparent.needsDetach(true), "parented child must detach");

        check(ViewReparent.canAdd(false, false), "orphan can add");
        check(!ViewReparent.canAdd(true, false), "parented child cannot add without detach");
        check(ViewReparent.canAdd(true, true), "detach unlocks add");
        check(ViewReparent.canAdd(false, true), "detach on orphan still fine");

        System.out.println("ViewReparentTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
