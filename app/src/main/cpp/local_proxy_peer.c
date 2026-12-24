#include <arpa/inet.h>
#include <dirent.h>
#include <jni.h>
#include <limits.h>
#include <netinet/in.h>
#include <stdbool.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>

static bool loopback_endpoint(const struct sockaddr_storage *address, int port) {
    if (address->ss_family == AF_INET) {
        const struct sockaddr_in *v4 = (const struct sockaddr_in *)address;
        return v4->sin_port == htons(port) && v4->sin_addr.s_addr == htonl(INADDR_LOOPBACK);
    }
    if (address->ss_family == AF_INET6) {
        const struct sockaddr_in6 *v6 = (const struct sockaddr_in6 *)address;
        const uint32_t loopback = htonl(INADDR_LOOPBACK);
        return v6->sin6_port == htons(port) && IN6_IS_ADDR_V4MAPPED(&v6->sin6_addr) &&
            memcmp(&v6->sin6_addr.s6_addr[12], &loopback, sizeof(loopback)) == 0;
    }
    return false;
}

static bool connected_to_proxy(int fd, int client_port, int proxy_port) {
    struct sockaddr_storage endpoint;
    socklen_t size = sizeof(endpoint);
    if (getpeername(fd, (struct sockaddr *)&endpoint, &size) != 0 ||
        !loopback_endpoint(&endpoint, proxy_port)) return false;
    size = sizeof(endpoint);
    if (getsockname(fd, (struct sockaddr *)&endpoint, &size) != 0 ||
        !loopback_endpoint(&endpoint, client_port)) return false;
    int type;
    size = sizeof(type);
    return getsockopt(fd, SOL_SOCKET, SO_TYPE, &type, &size) == 0 && type == SOCK_STREAM;
}

JNIEXPORT jboolean JNICALL
Java_com_webtoapp_core_webview_LocalProxyPeer_ownsConnection(
        JNIEnv *env, jobject self, jint client_port, jint proxy_port) {
    (void)env;
    (void)self;
    DIR *descriptors = opendir("/proc/self/fd");
    if (!descriptors) return JNI_FALSE;
    jboolean found = JNI_FALSE;
    struct dirent *entry;
    while ((entry = readdir(descriptors)) != NULL) {
        char *end;
        long fd = strtol(entry->d_name, &end, 10);
        if (*end || fd < 0 || fd > INT_MAX) continue;
        if (connected_to_proxy((int)fd, client_port, proxy_port)) {
            found = JNI_TRUE;
            break;
        }
    }
    closedir(descriptors);
    return found;
}
