#define _GNU_SOURCE
#include <dlfcn.h>
#include <errno.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

int rename(const char *source, const char *destination) {
    int (*real_rename)(const char *, const char *) = dlsym(RTLD_NEXT, "rename");
    const char *filename = strrchr(destination, '/');
    const char *switch_path = getenv("RHAF_TEST_FAIL_FINAL_SAVE");
    if (filename == NULL || strcmp(filename, "/registry.json") != 0 ||
        switch_path == NULL || access(switch_path, F_OK) != 0) {
        return real_rename(source, destination);
    }

    // The marker save still contains the conventional namespace. Fail only its removal.
    FILE *snapshot = fopen(source, "r");
    if (snapshot == NULL) {
        return -1;
    }

    char *line = NULL;
    size_t capacity = 0;
    int contains_namespace = 0;
    while (getline(&line, &capacity, snapshot) != -1) {
        if (strstr(line, "\"cleanup-all\"") != NULL) {
            contains_namespace = 1;
            break;
        }
    }
    free(line);
    fclose(snapshot);

    if (contains_namespace) {
        return real_rename(source, destination);
    }

    // Signal that the final snapshot is ready and wait for the test to release the write.
    FILE *signal = fopen(switch_path, "w");
    if (signal == NULL) {
        return -1;
    }
    fputs("final snapshot ready\n", signal);
    fclose(signal);
    for (int attempt = 0; attempt < 1000 && access(switch_path, F_OK) == 0; ++attempt) {
        usleep(10000);
    }
    errno = EIO;
    return -1;
}
