package com.micheleyin.apricotnative;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.List;

public final class GpuDriversTest {
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("apricot-drivers").toFile();
        try {
            check(GpuDrivers.list(dir, false).equals(java.util.Arrays.asList("system")),
                    "an empty folder lists the system driver");
            check(GpuDrivers.list(dir, true).equals(java.util.Arrays.asList("system", "turnip")),
                    "a packed Turnip is listed after the system driver");
            File added = new File(dir, "mesa-25");
            added.mkdirs();
            Files.write(new File(added, "meta.json").toPath(),
                    "{\"name\":\"Mesa Turnip\",\"driverVersion\":\"25.1.0\",\"libraryName\":\"libvulkan.so\"}"
                            .getBytes("UTF-8"));
            check(GpuDrivers.label(dir, "mesa-25").equals("Mesa Turnip 25.1.0 (added)"),
                    "an added driver is named from its meta.json");
            check(GpuDrivers.title(dir, "mesa-25").equals("Mesa Turnip"),
                    "the phone list shows the driver name on its own");
            check(GpuDrivers.detail(dir, "mesa-25").equals("25.1.0"),
                    "the phone list puts the version under the name");
            check(GpuDrivers.title(dir, "system").equals("System")
                            && GpuDrivers.detail(dir, "system").equals("This device's own driver"),
                    "System is named and explained separately");
            check(GpuDrivers.detail(dir, "turnip").equals("Built in"),
                    "the packed Turnip is marked built in");
            byte[] elf = new byte[64];
            elf[0] = 0x7f;
            elf[1] = 'E';
            elf[2] = 'L';
            elf[3] = 'F';
            elf[4] = 2;
            elf[18] = (byte) 183;
            String name = GpuDrivers.install(dir, new ByteArrayInputStream(elf), "libvulkan_custom.so");
            check("vulkan_custom".equals(name), "a bare library is kept under its name");
            List<String> listed = GpuDrivers.list(dir, false);
            check(listed.contains("vulkan_custom") && listed.get(0).equals("system"),
                    "an installed driver is listed");
            GpuDrivers.rememberOrigin(dir, "vulkan_custom",
                    "https://github.com/o/r/releases/download/v1/driver.zip", "driver.zip");
            check(GpuDrivers.hasAsset(dir,
                            "https://github.com/o/r/releases/download/v1/driver.zip", "driver.zip"),
                    "a driver installed from a release is marked installed");
            check(!GpuDrivers.hasAsset(dir,
                            "https://github.com/o/r/releases/download/v2/other.zip", "other.zip"),
                    "a different release file is not marked installed");
            try {
                GpuDrivers.install(dir, new ByteArrayInputStream("nope".getBytes("UTF-8")), "notes.txt");
                throw new AssertionError("a text file is not a driver");
            } catch (GpuDrivers.NotDriver expected) {
            }
            GpuDrivers.delete(dir, "vulkan_custom", null);
            check(!new File(dir, "vulkan_custom").exists(), "an added driver can be removed");
            check(!GpuDrivers.hasAsset(dir,
                            "https://github.com/o/r/releases/download/v1/driver.zip", "driver.zip"),
                    "removing the driver clears its installed mark");
        } finally {
            GpuDrivers.deleteAll(dir);
        }
        System.out.println("GpuDriversTest passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
