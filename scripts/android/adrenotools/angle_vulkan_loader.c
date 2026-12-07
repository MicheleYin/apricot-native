#define _GNU_SOURCE
#include <adrenotools/driver.h>
#include <android/log.h>
#include <dlfcn.h>
#include <limits.h>
#include <pthread.h>
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>

#define LOG_TAG "ApricotANGLE"

typedef void *(*OpenLibVulkan)(int, int, const char *, const char *, const char *, const char *, const char *,
                               void **);

static pthread_mutex_t helper_mutex = PTHREAD_MUTEX_INITIALIZER;
static void *helper_handle;
static OpenLibVulkan open_libvulkan;

static void log_error(const char *message) {
    __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "%s", message);
}

static bool ensure_helper(void) {
    pthread_mutex_lock(&helper_mutex);
    if (open_libvulkan != NULL) {
        pthread_mutex_unlock(&helper_mutex);
        return true;
    }

    helper_handle = dlopen("libnxadreno.so", RTLD_NOW | RTLD_LOCAL);
    if (helper_handle == NULL) {
        log_error("could not load libnxadreno.so");
        pthread_mutex_unlock(&helper_mutex);
        return false;
    }
    open_libvulkan = (OpenLibVulkan)dlsym(helper_handle, "adrenotools_open_libvulkan");
    if (open_libvulkan == NULL) {
        log_error("libnxadreno.so has no adrenotools_open_libvulkan");
        dlclose(helper_handle);
        helper_handle = NULL;
        pthread_mutex_unlock(&helper_mutex);
        return false;
    }
    pthread_mutex_unlock(&helper_mutex);
    return true;
}

__attribute__((visibility("default")))
void *apricot_angle_open_libvulkan(void) {
    const char *driver = getenv("ZAKURO_VK_DRIVER");
    if (driver == NULL || driver[0] == '\0' || strcmp(driver, "system") == 0) {
        log_error("ANGLE custom Vulkan loader requested without a selected driver");
        return NULL;
    }
    const char *driver_library = getenv("ZAKURO_VK_DRIVER_LIBRARY");
    if (driver_library == NULL || driver_library[0] == '\0' || strcmp(driver_library, "system") == 0) {
        log_error("custom Vulkan driver library path was not provided to ANGLE");
        return NULL;
    }

    char library_path[PATH_MAX];
    if (realpath(driver_library, library_path) == NULL) {
        log_error("custom Vulkan driver library path is unavailable");
        return NULL;
    }
    if (strncmp(library_path, "/data/", 6) != 0 ||
        strncmp(library_path, "/data/local/tmp/", 16) == 0) {
        log_error("custom Vulkan driver must be in app-private storage");
        return NULL;
    }
    struct stat status;
    if (stat(library_path, &status) != 0 || !S_ISREG(status.st_mode)) {
        log_error("custom Vulkan driver path is not a regular file");
        return NULL;
    }

    char driver_directory[PATH_MAX];
    if (snprintf(driver_directory, sizeof(driver_directory), "%s", library_path) >=
        (int)sizeof(driver_directory)) {
        log_error("custom Vulkan driver path is too long");
        return NULL;
    }
    char *library_name = strrchr(driver_directory, '/');
    if (library_name == NULL || library_name[1] == '\0') {
        log_error("custom Vulkan driver path has no library filename");
        return NULL;
    }
    library_name++;

    Dl_info own_library;
    if (dladdr((void *)&apricot_angle_open_libvulkan, &own_library) == 0 ||
        own_library.dli_fname == NULL) {
        log_error("could not locate Apricot's native-library directory");
        return NULL;
    }
    char hook_directory[PATH_MAX];
    if (snprintf(hook_directory, sizeof(hook_directory), "%s", own_library.dli_fname) >=
        (int)sizeof(hook_directory)) {
        log_error("Apricot's native-library path is too long");
        return NULL;
    }
    char *separator = strrchr(hook_directory, '/');
    if (separator == NULL) {
        log_error("Apricot's native-library path has no directory");
        return NULL;
    }
    separator[1] = '\0';

    if (!ensure_helper()) {
        return NULL;
    }
    void *driver_handle = open_libvulkan(RTLD_NOW, ADRENOTOOLS_DRIVER_CUSTOM, NULL, hook_directory,
                                         driver_directory, library_name, NULL, NULL);
    if (driver_handle == NULL) {
        log_error("libadrenotools could not load the selected ANGLE Vulkan driver");
        return NULL;
    }
    if (dlsym(driver_handle, "vkGetInstanceProcAddr") == NULL) {
        log_error("selected ANGLE Vulkan driver has no vkGetInstanceProcAddr");
        dlclose(driver_handle);
        return NULL;
    }
    __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "loaded custom Vulkan driver for ANGLE: %s",
                        library_path);
    return driver_handle;
}
