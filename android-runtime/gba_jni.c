#include <jni.h>
#include <stdint.h>
#include <stddef.h>
extern int32_t thor_gba_reset(void);
extern void thor_install_panic_hook(void);
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)vm; (void)reserved; thor_install_panic_hook(); return JNI_VERSION_1_6;
}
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

#ifdef THOR_GBA_ONDEVICE
extern int32_t thor_gba_compile_local(const char *, const char *, const char *, char *, size_t);
extern int32_t thor_gba_reset_local(const char *);
static _Thread_local JNIEnv *stage_env;
static _Thread_local jobject stage_receiver;
static _Thread_local jmethodID stage_method;
void thor_compiler_stage(const char *stage) {
    JNIEnv *e=stage_env;
    if (!e || !stage_receiver || !stage_method || (*e)->ExceptionCheck(e)) return;
    jstring text=(*e)->NewStringUTF(e,stage);
    if(text) {
        (*e)->CallVoidMethod(e,stage_receiver,stage_method,text);
        (*e)->DeleteLocalRef(e,text);
    }
    // Diagnostics are best effort, never replace the actual compiler result.
    if((*e)->ExceptionCheck(e))(*e)->ExceptionClear(e);
}
JNIEXPORT jstring JNICALL Java_org_thorrecomp_gba_CompileService_compileNative(JNIEnv *e,jobject c,jstring dir,jstring lib,jstring inc) {
    jclass cls=(*e)->GetObjectClass(e,c);
    if(cls) {
        stage_method=(*e)->GetMethodID(e,cls,"nativeStage","(Ljava/lang/String;)V");
        (*e)->DeleteLocalRef(e,cls);
    }
    if((*e)->ExceptionCheck(e))(*e)->ExceptionClear(e);
    stage_env=e;stage_receiver=c;
    const char *d=(*e)->GetStringUTFChars(e,dir,NULL);
    const char *l=(*e)->GetStringUTFChars(e,lib,NULL);
    const char *i=(*e)->GetStringUTFChars(e,inc,NULL);
    char error[8192]={0};
    int code=-1;
    if(d&&l&&i) code=thor_gba_compile_local(d,l,i,error,sizeof(error));
    if(d)(*e)->ReleaseStringUTFChars(e,dir,d);
    if(l)(*e)->ReleaseStringUTFChars(e,lib,l);
    if(i)(*e)->ReleaseStringUTFChars(e,inc,i);
    stage_env=NULL;stage_receiver=NULL;stage_method=NULL;
    if((*e)->ExceptionCheck(e))return NULL;
    if(code==0)return NULL;
    // Native diagnostics may contain non-ASCII paths. Guarantee valid JNI text.
    for(size_t n=0;error[n];n++)if((unsigned char)error[n]>127)error[n]='?';
    return (*e)->NewStringUTF(e,error[0]?error:"Native compiler failed without details");
}
JNIEXPORT jint JNICALL Java_org_thorrecomp_gba_GbaActivity_resetLocal(JNIEnv *e,jclass c,jstring dir) {
    (void)c; const char *d=(*e)->GetStringUTFChars(e,dir,NULL);
    if(!d)return -1;
    int32_t result=thor_gba_reset_local(d);
    (*e)->ReleaseStringUTFChars(e,dir,d);return result;
}
#endif

extern size_t thor_gba_diagnostic(uint8_t *, size_t);
JNIEXPORT jstring JNICALL Java_org_thorrecomp_gba_GbaActivity_diagnostic(JNIEnv *e,jclass c) {
    (void)c; uint8_t buf[1024]={0};
    thor_gba_diagnostic(buf,sizeof(buf));
    for(size_t n=0;buf[n];n++)if(buf[n]>127)buf[n]='?';
    return (*e)->NewStringUTF(e,(const char *)buf);
}
