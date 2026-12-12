#include <dlfcn.h>
#include <pthread.h>
#include <stddef.h>

typedef struct AIBinder_Class AIBinder_Class;
typedef void (*set_names_fn)(AIBinder_Class *, const char *const *, size_t);

static set_names_fn system_set_names;
static pthread_once_t names_once = PTHREAD_ONCE_INIT;

static void find_system_set_names(void) {
    void *lib = dlopen("libbinder_ndk.so", RTLD_NOW | RTLD_LOCAL);
    if (lib) {
        system_set_names = (set_names_fn)dlsym(lib, "AIBinder_Class_setTransactionCodeToFunctionNameMap");
    }
}

__attribute__((visibility("default")))
void AIBinder_Class_setTransactionCodeToFunctionNameMap(AIBinder_Class *clazz, const char *const *names, size_t length) {
    pthread_once(&names_once, find_system_set_names);
    if (system_set_names) {
        system_set_names(clazz, names, length);
    }
}
