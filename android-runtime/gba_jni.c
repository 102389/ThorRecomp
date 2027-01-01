#include <jni.h>
#include <stdint.h>
#include <stddef.h>
extern int32_t thor_gba_reset(void);
extern void thor_gba_stop(void);
extern int32_t thor_gba_frame(uint16_t, uint32_t *, int16_t *);
extern uint64_t thor_gba_native_calls(void);
JNIEXPORT jint JNICALL Java_org_thorrecomp_gba_GbaActivity_reset(JNIEnv *env, jclass clazz) {
    (void)env; (void)clazz; return thor_gba_reset();
}
JNIEXPORT void JNICALL Java_org_thorrecomp_gba_GbaActivity_stop(JNIEnv *env, jclass clazz) {
    (void)env; (void)clazz; thor_gba_stop();
}
JNIEXPORT jlong JNICALL Java_org_thorrecomp_gba_GbaActivity_calls(JNIEnv *env, jclass clazz) {
    (void)env; (void)clazz; return (jlong)thor_gba_native_calls();
}
JNIEXPORT jint JNICALL Java_org_thorrecomp_gba_GbaActivity_frame(JNIEnv *env, jclass clazz, jint keys, jintArray pixels, jshortArray audio) {
    (void)clazz;
    if (!pixels || !audio || (*env)->GetArrayLength(env, pixels) != 38400 || (*env)->GetArrayLength(env, audio) != 8192) return -5;
    jint *p = (*env)->GetIntArrayElements(env, pixels, NULL);
    if (!p) return -6;
    jshort *a = (*env)->GetShortArrayElements(env, audio, NULL);
    if (!a) { (*env)->ReleaseIntArrayElements(env, pixels, p, JNI_ABORT); return -6; }
    int32_t count = thor_gba_frame((uint16_t)keys, (uint32_t *)p, (int16_t *)a);
    (*env)->ReleaseShortArrayElements(env, audio, a, count < 0 ? JNI_ABORT : 0);
    (*env)->ReleaseIntArrayElements(env, pixels, p, count < 0 ? JNI_ABORT : 0);
    return count;
}

extern int32_t thor_gba_save(uint8_t *, size_t);
extern int32_t thor_gba_load(const uint8_t *, size_t);
JNIEXPORT jint JNICALL Java_org_thorrecomp_gba_GbaActivity_readBackup(JNIEnv *env, jclass clazz, jbyteArray data) {
    (void)clazz;
    if (!data || (*env)->GetArrayLength(env, data) != 131072) return -5;
    jbyte *p = (*env)->GetByteArrayElements(env, data, NULL);
    if (!p) return -6;
    int32_t count = thor_gba_save((uint8_t *)p, 131072);
    (*env)->ReleaseByteArrayElements(env, data, p, count < 0 ? JNI_ABORT : 0);
    return count;
}
JNIEXPORT jint JNICALL Java_org_thorrecomp_gba_GbaActivity_writeBackup(JNIEnv *env, jclass clazz, jbyteArray data) {
    (void)clazz;
    if (!data) return -5;
    jsize count = (*env)->GetArrayLength(env, data);
    if (count < 1 || count > 131072) return -5;
    jbyte *p = (*env)->GetByteArrayElements(env, data, NULL);
    if (!p) return -6;
    int32_t result = thor_gba_load((uint8_t *)p, (size_t)count);
    (*env)->ReleaseByteArrayElements(env, data, p, JNI_ABORT);
    return result;
}
