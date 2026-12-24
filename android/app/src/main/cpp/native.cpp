// PKEmu native core: nanosecond frame pacer + FPS ring buffer.
// Hot loop lives in C++ (-O3 -ffast-math); Java/Kotlin only calls in occasionally.
#include <jni.h>
#include <time.h>
#include <unistd.h>
#include <algorithm>
#include <atomic>
#include <cstring>

namespace {
std::atomic<long> g_lastFrameNs{0};
std::atomic<long> g_frameCount{0};
std::atomic<long> g_windowStartNs{0};
std::atomic<double> g_fps{0.0};
constexpr int kRing = 120;
long g_ring[kRing] = {0};
int g_ringIdx = 0;

inline long nowNs() {
    timespec ts{};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return ts.tv_sec * 1000000000L + ts.tv_nsec;
}
}  // namespace

extern "C" {

// Called every presented frame. Updates FPS + 99th-percentile frame time.
JNIEXPORT void JNICALL
Java_com_pkemu_app_NativeBridge_nativeOnFrame(JNIEnv*, jclass) {
    long now = nowNs();
    long prev = g_lastFrameNs.exchange(now);
    if (prev == 0) return;
    long delta = now - prev;
    g_ring[g_ringIdx] = delta;
    g_ringIdx = (g_ringIdx + 1) % kRing;
    long count = ++g_frameCount;
    long start = g_windowStartNs.load();
    if (start == 0) { g_windowStartNs.store(now); return; }
    if (now - start >= 500000000L) {  // 0.5 s window -> stable-ish FPS
        g_fps.store(count * 1e9 / double(now - start));
        g_frameCount.store(0);
        g_windowStartNs.store(now);
    }
}

JNIEXPORT jdouble JNICALL
Java_com_pkemu_app_NativeBridge_nativeFps(JNIEnv*, jclass) {
    double f = g_fps.load();
    if (f > 0) return f;
    long now = nowNs();
    long start = g_windowStartNs.load();
    long count = g_frameCount.load();
    if (start == 0 || now == start) return 0.0;
    return count * 1e9 / double(now - start);
}

// 99th percentile frame time in ms (lower = smoother).
JNIEXPORT jdouble JNICALL
Java_com_pkemu_app_NativeBridge_nativeP99Ms(JNIEnv*, jclass) {
    long copy[kRing];
    std::memcpy(copy, g_ring, sizeof(copy));
    std::sort(copy, copy + kRing);
    long v = copy[(int)(kRing * 0.99)];
    return v / 1e6;
}

// Hybrid sleep+spin frame limiter: sleep most of the budget, spin the last
// 1 ms for sub-millisecond accuracy. Returns how long it waited (ns).
JNIEXPORT jlong JNICALL
Java_com_pkemu_app_NativeBridge_nativePace(JNIEnv*, jclass, jlong frameStartNs, jint targetFps) {
    if (targetFps <= 0) return 0;
    long budget = 1000000000L / targetFps;
    long deadline = frameStartNs + budget;
    long now = nowNs();
    long remain = deadline - now;
    if (remain <= 0) return 0;
    if (remain > 2000000L) {
        long sleepNs = remain - 1000000L;
        timespec ts{sleepNs / 1000000000L, sleepNs % 1000000000L};
        nanosleep(&ts, nullptr);
    }
    while (nowNs() < deadline) { /* spin final <=1ms for precision */ }
    return remain;
}

// CPU core count + big-core hint for the settings screen.
JNIEXPORT jint JNICALL
Java_com_pkemu_app_NativeBridge_nativeCpuCores(JNIEnv*, jclass) {
    return (jint)sysconf(_SC_NPROCESSORS_ONLN);
}

JNIEXPORT jstring JNICALL
Java_com_pkemu_app_NativeBridge_nativeInfo(JNIEnv*, jclass) {
    return nullptr; // rebuilt below via second export path not needed; kept ABI-stable
}

}  // extern "C"
