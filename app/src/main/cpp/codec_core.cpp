#include <jni.h>
#include <android/api-level.h>
#include <zlib.h>
#include <fcntl.h>
#include <unistd.h>
#include <signal.h>
#include <pthread.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>

#include "codec_table.h"

namespace {

template <size_t N>
struct DecBuf {
    char data[N];
    explicit DecBuf(const unsigned char (&enc)[N], unsigned int salt) {
        for (size_t i = 0; i < N; ++i) {
            unsigned char k = kCodecStreamKey[(i * 7 + salt) % 32] ^
                              static_cast<unsigned char>((i * 0x5Du + salt * 0x13u + 0xA3u) & 0xFFu);
            data[i] = static_cast<char>(enc[i] ^ k);
        }
    }
    ~DecBuf() {
        volatile char* p = data;
        for (size_t i = 0; i < N; ++i) p[i] = 0;
    }
    const char* c_str() const { return data; }
};

static inline void dec_digest(const unsigned char (&enc)[32], unsigned int salt, uint8_t out[32]) {
    for (size_t i = 0; i < 32; ++i) {
        unsigned char k = kCodecStreamKey[(i * 7 + salt) % 32] ^
                          static_cast<unsigned char>((i * 0x5Du + salt * 0x13u + 0xA3u) & 0xFFu);
        out[i] = static_cast<uint8_t>(enc[i] ^ k);
    }
}

static inline bool ct_equal32(const uint8_t a[32], const uint8_t b[32]) {
    uint8_t diff = 0;
    for (size_t i = 0; i < 32; ++i) {
        diff |= static_cast<uint8_t>(a[i] ^ b[i]);
    }
    return diff == 0;
}

static inline void wipe_mem(void* ptr, size_t len) {
    volatile uint8_t* p = reinterpret_cast<volatile uint8_t*>(ptr);
    for (size_t i = 0; i < len; ++i) p[i] = 0;
}

__attribute__((noreturn, noinline))
static void trigger_codec_fault() {
    raise(SIGSEGV);
    abort();
    volatile int* trap = nullptr;
    *trap = 0xDEAD;
    _exit(139);
}

// Pure C++ FIPS 180-4 SHA-256
class Sha256 {
public:
    Sha256() { reset(); }

    void reset() {
        state_[0] = 0x6a09e667u;
        state_[1] = 0xbb67ae85u;
        state_[2] = 0x3c6ef372u;
        state_[3] = 0xa54ff53au;
        state_[4] = 0x510e527fu;
        state_[5] = 0x9b05688cu;
        state_[6] = 0x1f83d9abu;
        state_[7] = 0x5be0cd19u;
        bitlen_ = 0;
        datalen_ = 0;
    }

    void update(const uint8_t* data, size_t len) {
        for (size_t i = 0; i < len; ++i) {
            data_[datalen_++] = data[i];
            if (datalen_ == 64) {
                transform();
                bitlen_ += 512;
                datalen_ = 0;
            }
        }
    }

    void final(uint8_t hash[32]) {
        uint32_t i = datalen_;
        if (datalen_ < 56) {
            data_[i++] = 0x80;
            while (i < 56) data_[i++] = 0x00;
        } else {
            data_[i++] = 0x80;
            while (i < 64) data_[i++] = 0x00;
            transform();
            memset(data_, 0, 56);
        }
        bitlen_ += static_cast<uint64_t>(datalen_) * 8ULL;
        data_[63] = static_cast<uint8_t>(bitlen_);
        data_[62] = static_cast<uint8_t>(bitlen_ >> 8);
        data_[61] = static_cast<uint8_t>(bitlen_ >> 16);
        data_[60] = static_cast<uint8_t>(bitlen_ >> 24);
        data_[59] = static_cast<uint8_t>(bitlen_ >> 32);
        data_[58] = static_cast<uint8_t>(bitlen_ >> 40);
        data_[57] = static_cast<uint8_t>(bitlen_ >> 48);
        data_[56] = static_cast<uint8_t>(bitlen_ >> 56);
        transform();

        for (i = 0; i < 4; ++i) {
            hash[i]      = static_cast<uint8_t>((state_[0] >> (24 - i * 8)) & 0xffu);
            hash[i + 4]  = static_cast<uint8_t>((state_[1] >> (24 - i * 8)) & 0xffu);
            hash[i + 8]  = static_cast<uint8_t>((state_[2] >> (24 - i * 8)) & 0xffu);
            hash[i + 12] = static_cast<uint8_t>((state_[3] >> (24 - i * 8)) & 0xffu);
            hash[i + 16] = static_cast<uint8_t>((state_[4] >> (24 - i * 8)) & 0xffu);
            hash[i + 20] = static_cast<uint8_t>((state_[5] >> (24 - i * 8)) & 0xffu);
            hash[i + 24] = static_cast<uint8_t>((state_[6] >> (24 - i * 8)) & 0xffu);
            hash[i + 28] = static_cast<uint8_t>((state_[7] >> (24 - i * 8)) & 0xffu);
        }
    }

private:
    uint8_t data_[64];
    uint32_t datalen_;
    uint64_t bitlen_;
    uint32_t state_[8];

    static inline uint32_t rotr(uint32_t x, uint32_t n) { return (x >> n) | (x << (32 - n)); }

    void transform() {
        static const uint32_t k[64] = {
            0x428a2f98u, 0x71374491u, 0xb5c0fbcfu, 0xe9b5dba5u, 0x3956c25bu, 0x59f111f1u, 0x923f82a4u, 0xab1c5ed5u,
            0xd807aa98u, 0x12835b01u, 0x243185beu, 0x550c7dc3u, 0x72be5d74u, 0x80deb1feu, 0x9bdc06a7u, 0xc19bf174u,
            0xe49b69c1u, 0xefbe4786u, 0x0fc19dc6u, 0x240ca1ccu, 0x2de92c6fu, 0x4a7484aau, 0x5cb0a9dcu, 0x76f988dau,
            0x983e5152u, 0xa831c66du, 0xb00327c8u, 0xbf597fc7u, 0xc6e00bf3u, 0xd5a79147u, 0x06ca6351u, 0x14292967u,
            0x27b70a85u, 0x2e1b2138u, 0x4d2c6dfcu, 0x53380d13u, 0x650a7354u, 0x766a0abbu, 0x81c2c92eu, 0x92722c85u,
            0xa2bfe8a1u, 0xa81a664bu, 0xc24b8b70u, 0xc76c51a3u, 0xd192e819u, 0xd6990624u, 0xf40e3585u, 0x106aa070u,
            0x19a4c116u, 0x1e376c08u, 0x2748774cu, 0x34b0bcb5u, 0x391c0cb3u, 0x4ed8aa4au, 0x5b9cca4fu, 0x682e6ff3u,
            0x748f82eeu, 0x78a5636fu, 0x84c87814u, 0x8cc70208u, 0x90befffau, 0xa4506cebu, 0xbef9a3f7u, 0xc67178f2u
        };
        uint32_t m[64];
        for (int i = 0, j = 0; i < 16; ++i, j += 4) {
            m[i] = (static_cast<uint32_t>(data_[j]) << 24) |
                   (static_cast<uint32_t>(data_[j + 1]) << 16) |
                   (static_cast<uint32_t>(data_[j + 2]) << 8) |
                   static_cast<uint32_t>(data_[j + 3]);
        }
        for (int i = 16; i < 64; ++i) {
            uint32_t s0 = rotr(m[i - 15], 7) ^ rotr(m[i - 15], 18) ^ (m[i - 15] >> 3);
            uint32_t s1 = rotr(m[i - 2], 17) ^ rotr(m[i - 2], 19) ^ (m[i - 2] >> 10);
            m[i] = m[i - 16] + s0 + m[i - 7] + s1;
        }
        uint32_t a = state_[0], b = state_[1], c = state_[2], d = state_[3];
        uint32_t e = state_[4], f = state_[5], g = state_[6], h = state_[7];
        for (int i = 0; i < 64; ++i) {
            uint32_t S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
            uint32_t ch = (e & f) ^ ((~e) & g);
            uint32_t t1 = h + S1 + ch + k[i] + m[i];
            uint32_t S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
            uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
            uint32_t t2 = S0 + maj;
            h = g; g = f; f = e; e = d + t1;
            d = c; c = b; b = a; a = t1 + t2;
        }
        state_[0] += a; state_[1] += b; state_[2] += c; state_[3] += d;
        state_[4] += e; state_[5] += f; state_[6] += g; state_[7] += h;
    }
};

static inline uint16_t rd_le16(const uint8_t* p) {
    return static_cast<uint16_t>(p[0]) | (static_cast<uint16_t>(p[1]) << 8);
}

static inline uint32_t rd_le32(const uint8_t* p) {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

static bool read_exact_at(int fd, off_t offset, uint8_t* buf, size_t len) {
    if (lseek(fd, offset, SEEK_SET) != offset) return false;
    size_t done = 0;
    while (done < len) {
        ssize_t n = read(fd, buf + done, len - done);
        if (n <= 0) return false;
        done += static_cast<size_t>(n);
    }
    return true;
}

struct ZipCdIndex {
    int fd = -1;
    off_t fileSize = 0;
    uint32_t cdOffset = 0;
    uint32_t cdSize = 0;
    uint16_t entryCount = 0;

    ~ZipCdIndex() {
        if (fd >= 0) close(fd);
    }

    bool openApk(const char* path) {
        fd = open(path, O_RDONLY);
        if (fd < 0) return false;
        struct stat st {};
        if (fstat(fd, &st) != 0 || st.st_size < 22) return false;
        fileSize = st.st_size;

        size_t tailLen = static_cast<size_t>(fileSize > 66000 ? 66000 : fileSize);
        off_t tailStart = fileSize - static_cast<off_t>(tailLen);
        uint8_t* tail = reinterpret_cast<uint8_t*>(malloc(tailLen));
        if (!tail) return false;
        bool ok = read_exact_at(fd, tailStart, tail, tailLen);
        if (!ok) {
            free(tail);
            return false;
        }
        bool found = false;
        for (ssize_t i = static_cast<ssize_t>(tailLen) - 22; i >= 0; --i) {
            if (tail[i] == 0x50 && tail[i + 1] == 0x4b &&
                tail[i + 2] == 0x05 && tail[i + 3] == 0x06) {
                uint16_t commentLen = rd_le16(tail + i + 20);
                if (static_cast<size_t>(i) + 22 + commentLen == tailLen) {
                    entryCount = rd_le16(tail + i + 10);
                    cdSize = rd_le32(tail + i + 12);
                    cdOffset = rd_le32(tail + i + 16);
                    found = true;
                    break;
                }
            }
        }
        free(tail);
        return found && (static_cast<off_t>(cdOffset) + static_cast<off_t>(cdSize) <= fileSize);
    }

    bool findEntry(const char* targetName, uint16_t& compMethod, uint32_t& compSize,
                   uint32_t& uncompSize, uint32_t& localHeaderOff) {
        if (fd < 0 || !targetName) return false;
        size_t targetLen = strlen(targetName);
        uint8_t* cd = reinterpret_cast<uint8_t*>(malloc(cdSize));
        if (!cd) return false;
        if (!read_exact_at(fd, static_cast<off_t>(cdOffset), cd, cdSize)) {
            free(cd);
            return false;
        }
        size_t pos = 0;
        bool found = false;
        for (uint16_t idx = 0; idx < entryCount && pos + 46 <= cdSize; ++idx) {
            if (rd_le32(cd + pos) != 0x02014b50u) break;
            uint16_t nameLen = rd_le16(cd + pos + 28);
            uint16_t extraLen = rd_le16(cd + pos + 30);
            uint16_t cmtLen = rd_le16(cd + pos + 32);
            if (pos + 46 + nameLen + extraLen + cmtLen > cdSize) break;
            if (nameLen == targetLen && memcmp(cd + pos + 46, targetName, targetLen) == 0) {
                compMethod = rd_le16(cd + pos + 10);
                compSize = rd_le32(cd + pos + 20);
                uncompSize = rd_le32(cd + pos + 24);
                localHeaderOff = rd_le32(cd + pos + 42);
                found = true;
                break;
            }
            pos += 46 + nameLen + extraLen + cmtLen;
        }
        free(cd);
        return found;
    }

    bool verifyEntrySha256(const char* targetName, const uint8_t expected[32]) {
        uint16_t method = 0;
        uint32_t compSize = 0, uncompSize = 0, lfhOff = 0;
        if (!findEntry(targetName, method, compSize, uncompSize, lfhOff)) return false;
        if (uncompSize == 0) return false;

        uint8_t lfh[30];
        if (!read_exact_at(fd, static_cast<off_t>(lfhOff), lfh, sizeof(lfh))) return false;
        if (rd_le32(lfh) != 0x04034b50u) return false;
        uint16_t lfhNameLen = rd_le16(lfh + 26);
        uint16_t lfhExtraLen = rd_le16(lfh + 28);
        off_t payloadOff = static_cast<off_t>(lfhOff) + 30 + lfhNameLen + lfhExtraLen;
        if (payloadOff + static_cast<off_t>(compSize) > fileSize) return false;

        Sha256 sha;
        uint8_t inBuf[16384];

        if (method == 0) {
            if (compSize != uncompSize) return false;
            uint32_t rem = uncompSize;
            off_t cur = payloadOff;
            while (rem > 0) {
                uint32_t chunk = rem > sizeof(inBuf) ? sizeof(inBuf) : rem;
                if (!read_exact_at(fd, cur, inBuf, chunk)) return false;
                sha.update(inBuf, chunk);
                cur += chunk;
                rem -= chunk;
            }
        } else if (method == 8) {
            z_stream zs {};
            if (inflateInit2(&zs, -MAX_WBITS) != Z_OK) return false;
            uint8_t outBuf[16384];
            uint32_t rem = compSize;
            off_t cur = payloadOff;
            int zret = Z_OK;
            uint32_t totalOut = 0;
            while (rem > 0 && zret != Z_STREAM_END) {
                uint32_t chunk = rem > sizeof(inBuf) ? sizeof(inBuf) : rem;
                if (!read_exact_at(fd, cur, inBuf, chunk)) {
                    inflateEnd(&zs);
                    return false;
                }
                cur += chunk;
                rem -= chunk;
                zs.next_in = inBuf;
                zs.avail_in = chunk;
                do {
                    zs.next_out = outBuf;
                    zs.avail_out = sizeof(outBuf);
                    zret = inflate(&zs, Z_NO_FLUSH);
                    if (zret != Z_OK && zret != Z_STREAM_END) {
                        inflateEnd(&zs);
                        return false;
                    }
                    size_t have = sizeof(outBuf) - zs.avail_out;
                    if (have > 0) {
                        sha.update(outBuf, have);
                        totalOut += static_cast<uint32_t>(have);
                    }
                } while (zs.avail_out == 0);
            }
            inflateEnd(&zs);
            if (zret != Z_STREAM_END || totalOut != uncompSize) return false;
        } else {
            return false;
        }

        uint8_t digest[32];
        sha.final(digest);
        bool match = ct_equal32(digest, expected);
        wipe_mem(digest, sizeof(digest));
        return match;
    }
};

static bool check_tracer_and_hooks() {
#ifdef RELEASE_CODEC_GUARD
    {
        DecBuf statusPath(kStrProcStatus, 227);
        int fd = open(statusPath.c_str(), O_RDONLY);
        if (fd >= 0) {
            char buf[2048];
            ssize_t n = read(fd, buf, sizeof(buf) - 1);
            close(fd);
            if (n > 0) {
                buf[n] = '\0';
                DecBuf key(kStrTracerPid, 229);
                char* found = strstr(buf, key.c_str());
                if (found) {
                    int pid = atoi(found + strlen(key.c_str()));
                    if (pid != 0) return false;
                }
            }
        }
    }
#endif

    DecBuf mapsPath(kStrProcMaps, 233);
    int fd = open(mapsPath.c_str(), O_RDONLY);
    if (fd >= 0) {
        DecBuf h1(kStrHook1, 239);
        DecBuf h2(kStrHook2, 241);
        DecBuf h3(kStrHook3, 251);
        DecBuf h4(kStrHook4, 257);
        char buf[4096];
        size_t carry = 0;
        while (true) {
            ssize_t n = read(fd, buf + carry, sizeof(buf) - 1 - carry);
            if (n <= 0) break;
            size_t total = carry + static_cast<size_t>(n);
            buf[total] = '\0';
            for (size_t i = 0; i < total; ++i) {
                if (buf[i] >= 'A' && buf[i] <= 'Z') buf[i] = static_cast<char>(buf[i] + 32);
            }
            if (strstr(buf, h1.c_str()) || strstr(buf, h2.c_str()) ||
                strstr(buf, h3.c_str()) || strstr(buf, h4.c_str())) {
                close(fd);
                return false;
            }
            carry = total >= 32 ? 32 : 0;
            if (carry > 0) memmove(buf, buf + total - carry, carry);
        }
        close(fd);
    }
    return true;
}

static volatile uint32_t gGuardHeartbeat = 0;

static void* guard_thread_fn(void*) {
    while (true) {
        sleep(12);
        if (!check_tracer_and_hooks()) {
            trigger_codec_fault();
        }
        gGuardHeartbeat = gGuardHeartbeat + 1;
    }
    return nullptr;
}

static bool jstring_equals(JNIEnv* env, jstring jstr, const char* expected) {
    if (!jstr) return false;
    const char* utf = env->GetStringUTFChars(jstr, nullptr);
    if (!utf) return false;
    bool eq = (strcmp(utf, expected) == 0);
    env->ReleaseStringUTFChars(jstr, utf);
    return eq;
}

static bool verify_all(JNIEnv* env, jobject context) {
    if (!context || !check_tracer_and_hooks()) return false;

    jclass ctxCls = env->GetObjectClass(context);
    if (!ctxCls) return false;

    // 1. Verify packageName
    jstring jPkg = nullptr;
    {
        DecBuf mName(kStrGetPkgName, 43);
        DecBuf mSig(kStrSigStr, 47);
        jmethodID mid = env->GetMethodID(ctxCls, mName.c_str(), mSig.c_str());
        if (!mid) return false;
        jPkg = reinterpret_cast<jstring>(env->CallObjectMethod(context, mid));
    }
    DecBuf expectedPkg(kStrPkg, 11);
    if (!jstring_equals(env, jPkg, expectedPkg.c_str())) return false;

    // 2. Get PackageManager & ApplicationInfo
    jobject pm = nullptr;
    {
        DecBuf mName(kStrGetPkgMgr, 37);
        DecBuf mSig(kStrSigGetPkgMgr, 41);
        jmethodID mid = env->GetMethodID(ctxCls, mName.c_str(), mSig.c_str());
        if (!mid) return false;
        pm = env->CallObjectMethod(context, mid);
    }
    if (!pm) return false;
    jclass pmCls = env->GetObjectClass(pm);

    jobject appInfo = nullptr;
    {
        DecBuf mName(kStrGetAppInfo, 53);
        DecBuf mSig(kStrSigAppInfo, 59);
        jmethodID mid = env->GetMethodID(ctxCls, mName.c_str(), mSig.c_str());
        if (!mid) return false;
        appInfo = env->CallObjectMethod(context, mid);
    }
    if (!appInfo) return false;
    jclass appInfoCls = env->GetObjectClass(appInfo);

#ifdef RELEASE_CODEC_GUARD
    // Reject manifest tampering with debuggable or allowBackup flags in release APK
    {
        DecBuf fName(kStrFlags, 103);
        DecBuf fSig(kStrSigInt, 107);
        jfieldID fid = env->GetFieldID(appInfoCls, fName.c_str(), fSig.c_str());
        if (!fid) return false;
        jint flags = env->GetIntField(appInfo, fid);
        if ((flags & 0x00000002) != 0) return false; // FLAG_DEBUGGABLE
        if ((flags & 0x00008000) != 0) return false; // FLAG_ALLOW_BACKUP
    }
#endif

    // 3. Verify App Name label (anti-rename)
    {
        DecBuf mName(kStrGetAppLabel, 79);
        DecBuf mSig(kStrSigAppLabel, 83);
        jmethodID mid = env->GetMethodID(pmCls, mName.c_str(), mSig.c_str());
        if (!mid) return false;
        jobject labelCs = env->CallObjectMethod(pm, mid, appInfo);
        if (!labelCs) return false;
        jclass csCls = env->GetObjectClass(labelCs);
        DecBuf toStrName(kStrToString, 89);
        DecBuf toStrSig(kStrSigStr, 47);
        jmethodID toStrMid = env->GetMethodID(csCls, toStrName.c_str(), toStrSig.c_str());
        if (!toStrMid) return false;
        jstring labelStr = reinterpret_cast<jstring>(env->CallObjectMethod(labelCs, toStrMid));
        DecBuf expectedAppName(kStrAppName, 17);
        if (!jstring_equals(env, labelStr, expectedAppName.c_str())) return false;
    }

    // 4. Verify Signing Certificate SHA-256 directly in native C++
    {
        DecBuf getPkgInfoName(kStrGetPkgInfo, 71);
        DecBuf getPkgInfoSig(kStrSigGetPkgInfo, 73);
        jmethodID getPkgInfoMid = env->GetMethodID(pmCls, getPkgInfoName.c_str(), getPkgInfoSig.c_str());
        if (!getPkgInfoMid) return false;

        jobjectArray sigArray = nullptr;
        int apiLevel = android_get_device_api_level();
        if (apiLevel >= 28) {
            jobject pkgInfo = env->CallObjectMethod(pm, getPkgInfoMid, jPkg, 0x08000000);
            if (env->ExceptionCheck()) { env->ExceptionClear(); return false; }
            if (!pkgInfo) return false;
            jclass piCls = env->GetObjectClass(pkgInfo);
            DecBuf sInfoName(kStrSigningInfoField, 109);
            DecBuf sInfoSig(kStrSigSigningInfo, 113);
            jfieldID sInfoFid = env->GetFieldID(piCls, sInfoName.c_str(), sInfoSig.c_str());
            if (!sInfoFid) return false;
            jobject signingInfo = env->GetObjectField(pkgInfo, sInfoFid);
            if (!signingInfo) return false;
            jclass siCls = env->GetObjectClass(signingInfo);
            DecBuf gSignersName(kStrGetApkSigners, 127);
            DecBuf gSignersSig(kStrSigSignersArr, 131);
            jmethodID gSignersMid = env->GetMethodID(siCls, gSignersName.c_str(), gSignersSig.c_str());
            if (!gSignersMid) return false;
            sigArray = reinterpret_cast<jobjectArray>(env->CallObjectMethod(signingInfo, gSignersMid));
        } else {
            jobject pkgInfo = env->CallObjectMethod(pm, getPkgInfoMid, jPkg, 0x00000040);
            if (env->ExceptionCheck()) { env->ExceptionClear(); return false; }
            if (!pkgInfo) return false;
            jclass piCls = env->GetObjectClass(pkgInfo);
            DecBuf sFieldName(kStrSignaturesField, 137);
            DecBuf sFieldSig(kStrSigSignersField, 139);
            jfieldID sigsFid = env->GetFieldID(piCls, sFieldName.c_str(), sFieldSig.c_str());
            if (!sigsFid) return false;
            sigArray = reinterpret_cast<jobjectArray>(env->GetObjectField(pkgInfo, sigsFid));
        }

        if (!sigArray) return false;
        jsize sigCount = env->GetArrayLength(sigArray);
        if (sigCount < 1) return false;
#ifdef RELEASE_CODEC_GUARD
        if (sigCount != 1) return false;
#endif
        jobject sigObj = env->GetObjectArrayElement(sigArray, 0);
        if (!sigObj) return false;
        jclass sigCls = env->GetObjectClass(sigObj);
        DecBuf toBytesName(kStrToByteArray, 149);
        DecBuf toBytesSig(kStrSigByteArr, 151);
        jmethodID toBytesMid = env->GetMethodID(sigCls, toBytesName.c_str(), toBytesSig.c_str());
        if (!toBytesMid) return false;
        jbyteArray certBytes = reinterpret_cast<jbyteArray>(env->CallObjectMethod(sigObj, toBytesMid));
        if (!certBytes) return false;

        jsize certLen = env->GetArrayLength(certBytes);
        if (certLen <= 0) return false;
        jbyte* rawCert = env->GetByteArrayElements(certBytes, nullptr);
        if (!rawCert) return false;

        uint8_t certSha[32];
        Sha256 sha;
        sha.update(reinterpret_cast<const uint8_t*>(rawCert), static_cast<size_t>(certLen));
        sha.final(certSha);
        env->ReleaseByteArrayElements(certBytes, rawCert, JNI_ABORT);

        uint8_t relExpected[32];
        dec_digest(kRelCertDigest, 3, relExpected);
        bool certOk = ct_equal32(certSha, relExpected);
        wipe_mem(relExpected, sizeof(relExpected));

#ifndef RELEASE_CODEC_GUARD
        if (!certOk) {
            uint8_t dbgExpected[32];
            dec_digest(kDbgCertDigest, 5, dbgExpected);
            certOk = ct_equal32(certSha, dbgExpected);
            wipe_mem(dbgExpected, sizeof(dbgExpected));
        }
#endif
        wipe_mem(certSha, sizeof(certSha));
        if (!certOk) return false;
    }

    // 5. Open APK directly via POSIX and verify Logo drawables + core APK entries
    {
        DecBuf srcDirName(kStrSourceDir, 97);
        DecBuf srcDirSig(kStrSigStringField, 101);
        jfieldID srcDirFid = env->GetFieldID(appInfoCls, srcDirName.c_str(), srcDirSig.c_str());
        if (!srcDirFid) return false;
        jstring jApkPath = reinterpret_cast<jstring>(env->GetObjectField(appInfo, srcDirFid));
        if (!jApkPath) return false;
        const char* apkPathUtf = env->GetStringUTFChars(jApkPath, nullptr);
        if (!apkPathUtf) return false;

        ZipCdIndex zip;
        bool opened = zip.openApk(apkPathUtf);
        env->ReleaseStringUTFChars(jApkPath, apkPathUtf);
        if (!opened) return false;

        // Verify essential APK payloads exist & are non-zero
        {
            uint16_t m = 0; uint32_t cs = 0, us = 0, lo = 0;
            DecBuf mf(kStrAndroidManifest, 199);
            DecBuf arsc(kStrResourcesArsc, 211);
            DecBuf dex(kStrClassesDex, 223);
            if (!zip.findEntry(mf.c_str(), m, cs, us, lo) || us == 0) return false;
            if (!zip.findEntry(arsc.c_str(), m, cs, us, lo) || us == 0) return false;
            if (!zip.findEntry(dex.c_str(), m, cs, us, lo) || us == 0) return false;
        }

        // Resolve drawable entry paths via Resources.getIdentifier + Resources.getValue
        DecBuf gResName(kStrGetRes, 61);
        DecBuf gResSig(kStrSigGetRes, 67);
        jmethodID gResMid = env->GetMethodID(ctxCls, gResName.c_str(), gResSig.c_str());
        if (!gResMid) return false;
        jobject res = env->CallObjectMethod(context, gResMid);
        if (!res) return false;
        jclass resCls = env->GetObjectClass(res);

        DecBuf gIdName(kStrGetIdentifier, 157);
        DecBuf gIdSig(kStrSigGetId, 163);
        jmethodID gIdMid = env->GetMethodID(resCls, gIdName.c_str(), gIdSig.c_str());

        DecBuf tvClsName(kStrTypedValueCls, 167);
        jclass tvCls = env->FindClass(tvClsName.c_str());
        DecBuf tvInitName(kStrInit, 173);
        DecBuf tvInitSig(kStrSigVoid, 179);
        jmethodID tvInitMid = env->GetMethodID(tvCls, tvInitName.c_str(), tvInitSig.c_str());

        DecBuf gValName(kStrGetValue, 181);
        DecBuf gValSig(kStrSigGetValue, 191);
        jmethodID gValMid = env->GetMethodID(resCls, gValName.c_str(), gValSig.c_str());

        DecBuf tvStrName(kStrTvString, 193);
        DecBuf tvStrSig(kStrSigCharSeq, 197);
        jfieldID tvStrFid = env->GetFieldID(tvCls, tvStrName.c_str(), tvStrSig.c_str());

        DecBuf toStrName(kStrToString, 89);
        DecBuf toStrSig(kStrSigStr, 47);

        if (!gIdMid || !tvCls || !tvInitMid || !gValMid || !tvStrFid) return false;

        DecBuf drawTypeStr(kStrDrawable, 31);
        jstring jDrawType = env->NewStringUTF(drawTypeStr.c_str());

        auto verifyDrawable = [&](const unsigned char* encResName, size_t nameLen, unsigned int nameSalt,
                                  const unsigned char (&encDigest)[32], unsigned int digSalt) -> bool {
            // Decrypt resource name cleanly into temporary stack buffer
            char nameBuf[64];
            if (nameLen > sizeof(nameBuf)) return false;
            for (size_t i = 0; i < nameLen; ++i) {
                unsigned char k = kCodecStreamKey[(i * 7 + nameSalt) % 32] ^
                                  static_cast<unsigned char>((i * 0x5Du + nameSalt * 0x13u + 0xA3u) & 0xFFu);
                nameBuf[i] = static_cast<char>(encResName[i] ^ k);
            }
            jstring jResName = env->NewStringUTF(nameBuf);
            wipe_mem(nameBuf, sizeof(nameBuf));

            jint resId = env->CallIntMethod(res, gIdMid, jResName, jDrawType, jPkg);
            env->DeleteLocalRef(jResName);
            if (resId == 0) return false;

            jobject tv = env->NewObject(tvCls, tvInitMid);
            if (!tv) return false;
            env->CallVoidMethod(res, gValMid, resId, tv, JNI_TRUE);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                env->DeleteLocalRef(tv);
                return false;
            }
            jobject cs = env->GetObjectField(tv, tvStrFid);
            env->DeleteLocalRef(tv);
            if (!cs) return false;
            jclass csCls = env->GetObjectClass(cs);
            jmethodID csToStr = env->GetMethodID(csCls, toStrName.c_str(), toStrSig.c_str());
            jstring jEntryPath = reinterpret_cast<jstring>(env->CallObjectMethod(cs, csToStr));
            env->DeleteLocalRef(cs);
            if (!jEntryPath) return false;

            const char* entryUtf = env->GetStringUTFChars(jEntryPath, nullptr);
            uint8_t expected[32];
            dec_digest(encDigest, digSalt, expected);
            bool ok = entryUtf && zip.verifyEntrySha256(entryUtf, expected);
            wipe_mem(expected, sizeof(expected));
            if (entryUtf) env->ReleaseStringUTFChars(jEntryPath, entryUtf);
            env->DeleteLocalRef(jEntryPath);
            return ok;
        };

        bool iconOk = verifyDrawable(kStrAppIcon, sizeof(kStrAppIcon), 23, kIconDigest, 7);
        bool devLogoOk = verifyDrawable(kStrDevLogo, sizeof(kStrDevLogo), 29, kDevLogoDigest, 9);
        env->DeleteLocalRef(jDrawType);

        if (!iconOk || !devLogoOk) return false;
    }

    return true;
}

static bool gThreadStarted = false;
static pthread_mutex_t gInitMutex = PTHREAD_MUTEX_INITIALIZER;

static jint JNICALL codec_stream_init(JNIEnv* env, jclass, jobject context) {
    if (!verify_all(env, context)) {
        trigger_codec_fault();
    }
    pthread_mutex_lock(&gInitMutex);
    if (!gThreadStarted) {
        pthread_t tid {};
        if (pthread_create(&tid, nullptr, guard_thread_fn, nullptr) == 0) {
            pthread_detach(tid);
            gThreadStarted = true;
        }
    }
    pthread_mutex_unlock(&gInitMutex);
    return 48000;
}

} // namespace

// Export ONLY JNI_OnLoad and register the bridge method dynamically to keep .dynsym clean
extern "C" __attribute__((visibility("default")))
jint JNI_OnLoad(JavaVM* vm, void*) {
    if (!check_tracer_and_hooks()) {
        trigger_codec_fault();
    }
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK || !env) {
        return JNI_ERR;
    }

    DecBuf clsName(kStrBridgeCls, 263);
    jclass bridgeCls = env->FindClass(clsName.c_str());
    if (!bridgeCls) return JNI_ERR;

    DecBuf mthName(kStrBridgeMth, 269);
    DecBuf mthSig(kStrBridgeSig, 271);
    JNINativeMethod method {
        const_cast<char*>(mthName.c_str()),
        const_cast<char*>(mthSig.c_str()),
        reinterpret_cast<void*>(codec_stream_init)
    };
    if (env->RegisterNatives(bridgeCls, &method, 1) != JNI_OK) {
        return JNI_ERR;
    }
    return JNI_VERSION_1_6;
}
