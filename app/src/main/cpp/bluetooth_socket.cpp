#include <jni.h>

// AirPods AACP 需要访问 Android 未公开的蓝牙 L2CAP 接口。
// 进程内豁免蓝牙相关类的隐藏接口限制，不需要 root 或 Xposed。
JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void* reserved) {
    JNIEnv* env = nullptr;
    bool attached = false;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        if (vm->AttachCurrentThread(&env, nullptr) != JNI_OK) {
            return JNI_VERSION_1_6;
        }
        attached = true;
    }

    jclass runtimeClass = env->FindClass("dalvik/system/VMRuntime");
    jclass stringClass = env->FindClass("java/lang/String");
    if (runtimeClass != nullptr && stringClass != nullptr) {
        jmethodID getRuntime = env->GetStaticMethodID(
            runtimeClass, "getRuntime", "()Ldalvik/system/VMRuntime;");
        jmethodID setExemptions = env->GetMethodID(
            runtimeClass, "setHiddenApiExemptions", "([Ljava/lang/String;)V");
        if (getRuntime != nullptr && setExemptions != nullptr) {
            jobject runtime = env->CallStaticObjectMethod(runtimeClass, getRuntime);
            jobjectArray prefixes = env->NewObjectArray(1, stringClass, nullptr);
            env->SetObjectArrayElement(prefixes, 0,
                env->NewStringUTF("Landroid/bluetooth/"));
            env->CallVoidMethod(runtime, setExemptions, prefixes);
            env->DeleteLocalRef(prefixes);
            if (runtime != nullptr) env->DeleteLocalRef(runtime);
        }
    }
    if (env->ExceptionCheck()) env->ExceptionClear();
    if (attached) vm->DetachCurrentThread();
    return JNI_VERSION_1_6;
}
