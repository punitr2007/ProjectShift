// A small library of its own, so that the start menu can look at the GPU without loading the game.
#include <jni.h>
#include <vulkan/vulkan.h>

// The name of the GPU, and the first thing the game needs that it lacks, empty for nothing. The SDK refuses a GPU for the
// same reasons when the game starts, see VulkanDevice::CreateIfSupported. A phone has one GPU, so only the first counts.
// Both are empty when there is no answer.
extern "C" JNIEXPORT jobjectArray JNICALL Java_local_nfsshift_recomp_Gpu_look(JNIEnv* env, jclass) {
  VkPhysicalDeviceProperties properties = {};
  const char* missing = "";
  VkApplicationInfo app = {};  // Without it, the emulator shows no GPU.
  app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
  app.apiVersion = VK_API_VERSION_1_1;
  VkInstanceCreateInfo info = {};
  info.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
  info.pApplicationInfo = &app;
  VkInstance instance = VK_NULL_HANDLE;
  if (vkCreateInstance(&info, nullptr, &instance) == VK_SUCCESS) {
    VkPhysicalDevice device = VK_NULL_HANDLE;
    uint32_t count = 1;
    if (vkEnumeratePhysicalDevices(instance, &count, &device) >= VK_SUCCESS && count) {  // VK_INCOMPLETE is fine too.
      VkPhysicalDeviceFeatures features;
      vkGetPhysicalDeviceProperties(device, &properties);
      vkGetPhysicalDeviceFeatures(device, &features);
      missing = !features.independentBlend                 ? "independentBlend"
                : !features.fragmentStoresAndAtomics       ? "fragmentStoresAndAtomics"
                : !features.vertexPipelineStoresAndAtomics ? "vertexPipelineStoresAndAtomics"
                : !features.fillModeNonSolid               ? "fillModeNonSolid"
                                                           : "";
    }
    vkDestroyInstance(instance, nullptr);
  }
  jobjectArray result = env->NewObjectArray(2, env->FindClass("java/lang/String"), nullptr);
  env->SetObjectArrayElement(result, 0, env->NewStringUTF(properties.deviceName));
  env->SetObjectArrayElement(result, 1, env->NewStringUTF(missing));
  return result;
}
