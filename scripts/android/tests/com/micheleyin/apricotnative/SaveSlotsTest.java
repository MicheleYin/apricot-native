package com.micheleyin.apricotnative;

import java.io.File;
import java.nio.file.Files;

public final class SaveSlotsTest {
    public static void main(String[] args) throws Exception {
        File pack = Files.createTempDirectory("apricot-slots").toFile();
        File data = SaveSlots.dataDir(pack);
        check(data.equals(new File(pack, "data")), "data folder");
        check(SaveSlots.stateFile(data, 2).getName().equals("state-2.bin"), "state name");
        check(SaveSlots.pictureFile(data, 2).getName().equals("state-2.png"), "picture name");
        check(!SaveSlots.saved(data, 1), "missing slot is empty");
        data.mkdirs();
        Files.write(SaveSlots.stateFile(data, 1).toPath(), new byte[] {1});
        check(SaveSlots.saved(data, 1), "written slot is saved");
        check(SaveSlots.slotSummary(data, 1).length() > 0, "saved slot has a summary");
        check("Empty".equals(SaveSlots.slotSummary(data, 3)), "empty slot");
        check(SaveSlots.whenLabel(0L).isEmpty(), "no time");
        System.out.println("SaveSlotsTest ok");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
