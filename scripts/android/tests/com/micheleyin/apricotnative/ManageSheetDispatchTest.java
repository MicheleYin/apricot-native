package com.micheleyin.apricotnative;

/** JDK-only checks for Manage › Build post-after-dismiss (#33). */
public final class ManageSheetDispatchTest {
    public static void main(String[] args) {
        check(ManageSheetDispatch.hostAfterDismiss(true, true)
                        == ManageSheetDispatch.Host.TOOLBAR,
                "toolbar preferred over decor");
        check(ManageSheetDispatch.hostAfterDismiss(false, true)
                        == ManageSheetDispatch.Host.DECOR,
                "decor when toolbar missing");
        check(ManageSheetDispatch.hostAfterDismiss(false, false)
                        == ManageSheetDispatch.Host.INLINE,
                "inline when nothing attached");

        check(!ManageSheetDispatch.sheetContentSafeAfterDismiss(),
                "sheet content must not host the post after dismiss");
        check(ManageSheetDispatch.shouldPost(ManageSheetDispatch.Host.TOOLBAR),
                "toolbar posts");
        check(ManageSheetDispatch.shouldPost(ManageSheetDispatch.Host.DECOR),
                "decor posts");
        check(!ManageSheetDispatch.shouldPost(ManageSheetDispatch.Host.INLINE),
                "inline runs now");

        System.out.println("ManageSheetDispatchTest passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
