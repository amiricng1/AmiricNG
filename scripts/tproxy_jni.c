/*
 * Replacement for hev-socks5-tunnel's own hev-jni.c.
 *
 * The stock JNI_OnLoad (FindClass + RegisterNatives) failed on some devices with
 * "JNI_OnLoad failed". This version has a trivial JNI_OnLoad and exports the natives under
 * their standard JNI names, so Android resolves them lazily and no class lookup can fail.
 *
 * Java side: package hev.htproxy; class TProxyService { static native ... }
 */
#include <jni.h>
#include <pthread.h>
#include <stddef.h>
#include <stdlib.h>
#include <string.h>

/* weak: never a link error, checked at run time (names differ between hev versions) */
extern int hev_socks5_tunnel_main_from_file (const char *config_path, int tun_fd) __attribute__ ((weak));
extern int hev_socks5_tunnel_main (const char *config_path, int tun_fd) __attribute__ ((weak));
extern void hev_socks5_tunnel_quit (void) __attribute__ ((weak));
extern void hev_socks5_tunnel_stats (size_t *tx_packets, size_t *tx_bytes, size_t *rx_packets, size_t *rx_bytes) __attribute__ ((weak));

typedef struct {
    char *path;
    int fd;
} ThreadData;

static pthread_t g_thread;
static volatile int g_running = 0;

static void *
thread_handler (void *arg)
{
    ThreadData *d = (ThreadData *)arg;
    if (hev_socks5_tunnel_main_from_file)
        hev_socks5_tunnel_main_from_file (d->path, d->fd);
    else if (hev_socks5_tunnel_main)
        hev_socks5_tunnel_main (d->path, d->fd);
    free (d->path);
    free (d);
    g_running = 0;
    return NULL;
}

JNIEXPORT jint JNICALL
JNI_OnLoad (JavaVM *vm, void *reserved)
{
    (void)vm;
    (void)reserved;
    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL
Java_hev_htproxy_TProxyService_TProxyStartService (JNIEnv *env, jclass cls, jstring config_path, jint fd)
{
    const char *p;
    ThreadData *d;
    (void)cls;
    if (g_running)
        return;
    p = (*env)->GetStringUTFChars (env, config_path, NULL);
    if (!p)
        return;
    d = (ThreadData *)malloc (sizeof (ThreadData));
    d->path = strdup (p);
    d->fd = fd;
    (*env)->ReleaseStringUTFChars (env, config_path, p);
    g_running = 1;
    if (pthread_create (&g_thread, NULL, thread_handler, d) != 0) {
        g_running = 0;
        free (d->path);
        free (d);
    }
}

JNIEXPORT void JNICALL
Java_hev_htproxy_TProxyService_TProxyStopService (JNIEnv *env, jclass cls)
{
    (void)env;
    (void)cls;
    if (!g_running)
        return;
    if (hev_socks5_tunnel_quit)
        hev_socks5_tunnel_quit ();
    pthread_join (g_thread, NULL);
    g_running = 0;
}

JNIEXPORT jlongArray JNICALL
Java_hev_htproxy_TProxyService_TProxyGetStats (JNIEnv *env, jclass cls)
{
    size_t a = 0, b = 0, c = 0, e = 0;
    jlong v[4];
    jlongArray arr;
    (void)cls;
    if (hev_socks5_tunnel_stats)
        hev_socks5_tunnel_stats (&a, &b, &c, &e);
    arr = (*env)->NewLongArray (env, 4);
    if (!arr)
        return NULL;
    v[0] = (jlong)a;
    v[1] = (jlong)b;
    v[2] = (jlong)c;
    v[3] = (jlong)e;
    (*env)->SetLongArrayRegion (env, arr, 0, 4, v);
    return arr;
}
