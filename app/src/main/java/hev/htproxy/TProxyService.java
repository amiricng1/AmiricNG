package hev.htproxy;

/**
 * JNI bridge to hev-socks5-tunnel (tun fd -> local SOCKS5).
 * Static natives exactly like the library README. The library is loaded by the caller
 * (System.loadLibrary("hev-socks5-tunnel")) after this class is initialised.
 */
public class TProxyService {
    public static native void TProxyStartService(String configPath, int fd);
    public static native void TProxyStopService();
    public static native long[] TProxyGetStats();
}
