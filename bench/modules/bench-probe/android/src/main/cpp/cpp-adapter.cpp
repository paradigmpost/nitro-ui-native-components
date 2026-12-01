#include <jni.h>
#include <BenchProbe/private/benchprobeOnLoad.hpp>

#include <fbjni/fbjni.h>

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
  return facebook::jni::initialize(vm, []() {
    margelo::nitro::benchprobe::registerAllNatives();
  });
}
