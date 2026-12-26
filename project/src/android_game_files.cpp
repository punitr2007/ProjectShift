// The game in a folder the player chose with Android's picker. An app has no paths for such files: Java lists them by name
// and id, and Android opens one at a time as a file descriptor.

#include "android_game_files.h"

#include <cerrno>
#include <condition_variable>
#include <cstring>
#include <format>
#include <mutex>
#include <string>
#include <unordered_map>
#include <utility>
#include <vector>

#include <jni.h>
#include <sys/stat.h>
#include <unistd.h>

#include <rex/filesystem/file_system_error.h>
#include <rex/string/text.h>

namespace {

using rex::filesystem::BuildError;
using rex::filesystem::FileAttributes;
using rex::filesystem::FileStat;
using rex::filesystem::FileSystemError;

// Only Java can open a document, and a guest thread cannot call Java, as it runs on a stack that Java does not know. So a
// thread of GameFiles.java waits here for the ids of documents to open.
std::mutex g_mutex;
std::condition_variable g_changed;
const std::string* g_wanted = nullptr;
int g_opened = -1;

int OpenDocument(const std::string& id) {
  static std::mutex one_at_a_time;
  std::lock_guard turn(one_at_a_time);
  std::unique_lock lock(g_mutex);
  g_wanted = &id;
  g_changed.notify_all();
  g_changed.wait(lock, [] { return g_wanted == nullptr; });
  return g_opened;
}

class DocumentReader final : public rex::filesystem::IFileReader {
 public:
  DocumentReader(int descriptor, u64 size) : descriptor_(descriptor), size_(size) {}
  ~DocumentReader() override { close(descriptor_); }

  u64 GetSize() const override { return size_; }

  rex::Result<size_t> Read(std::span<u8> buffer, u64 offset) override {
    size_t done = 0;
    while (done < buffer.size()) {
      const ssize_t count =
          pread(descriptor_, buffer.data() + done, buffer.size() - done, static_cast<off_t>(offset + done));
      if (count < 0 && errno == EINTR) {
        continue;
      }
      if (count < 0) {
        return rex::Err<size_t>(BuildError(FileSystemError::kIO, std::strerror(errno)));
      }
      if (count == 0) {
        break;
      }
      done += static_cast<size_t>(count);
    }
    return done;
  }

 private:
  int descriptor_;
  u64 size_;
};

class ChosenFolder final : public rex::filesystem::IFileSystemProvider {
 public:
  ChosenFolder() { documents_[""].stat.attributes = FileAttributes::kDirectory; }

  /** Adds a document whose folder was added before. size is negative for a folder. */
  void Add(const std::string& path, std::string id, i64 size) {
    constexpr u64 kYear1970 = 116'444'736'000'000'000;  // As the engine does for a disc image.
    const size_t slash = path.rfind('\\');
    const std::string folder = slash == std::string::npos ? "" : path.substr(0, slash);
    Document& document = documents_[rex::string::utf8_lower_ascii(path)];
    document.id = std::move(id);
    document.stat.name = path.substr(slash + 1);  // npos + 1 is 0.
    document.stat.attributes = size < 0 ? FileAttributes::kDirectory : FileAttributes::kNormal;
    document.stat.size = size < 0 ? 0 : static_cast<u64>(size);
    document.stat.create_time = document.stat.access_time = document.stat.write_time = kYear1970;
    documents_[rex::string::utf8_lower_ascii(folder)].children.push_back(document.stat);
  }

  rex::Result<FileStat> Stat(std::string_view path) override {
    const Document* document = Find(path);
    return document ? rex::Result<FileStat>(document->stat) : rex::Err<FileStat>(NotFound(path));
  }

  rex::Result<std::vector<FileStat>> List(std::string_view path) override {
    const Document* document = Find(path);
    return document ? rex::Result<std::vector<FileStat>>(document->children)
                    : rex::Err<std::vector<FileStat>>(NotFound(path));
  }

  rex::Result<std::unique_ptr<rex::filesystem::IFileReader>> Open(std::string_view path) override {
    using Reader = std::unique_ptr<rex::filesystem::IFileReader>;
    const Document* document = Find(path);
    if (!document) {
      return rex::Err<Reader>(NotFound(path));
    }
    const int descriptor = OpenDocument(document->id);
    struct stat info = {};
    if (descriptor < 0 || fstat(descriptor, &info) != 0 || !S_ISREG(info.st_mode)) {
      if (descriptor >= 0) {
        close(descriptor);
      }
      return rex::Err<Reader>(BuildError(FileSystemError::kIO, std::format("Android did not open {}", path)));
    }
    return Reader(std::make_unique<DocumentReader>(descriptor, static_cast<u64>(info.st_size)));
  }

 private:
  struct Document {
    FileStat stat;
    std::string id;
    std::vector<FileStat> children;
  };

  static rex::Error NotFound(std::string_view path) {
    return BuildError(FileSystemError::kNotFound, std::format("{} is not in the chosen folder", path));
  }

  const Document* Find(std::string_view path) const {
    const auto found = documents_.find(rex::string::utf8_lower_ascii(path));
    return found == documents_.end() ? nullptr : &found->second;
  }

  std::unordered_map<std::string, Document> documents_;  // By path in lower case.
};

std::shared_ptr<ChosenFolder> g_chosen_folder;

std::string ToString(JNIEnv* env, jobjectArray strings, jsize i) {
  const auto string = static_cast<jstring>(env->GetObjectArrayElement(strings, i));
  const char* text = env->GetStringUTFChars(string, nullptr);
  std::string result = text;
  env->ReleaseStringUTFChars(string, text);
  env->DeleteLocalRef(string);
  return result;
}

}  // namespace

std::shared_ptr<rex::filesystem::IFileSystemProvider> GetChosenGameFiles() { return g_chosen_folder; }

// GameFiles.java. setDocuments comes before the game starts, on the thread that starts it.
extern "C" JNIEXPORT void JNICALL Java_local_nfsshift_recomp_GameFiles_setDocuments(JNIEnv* env, jclass,
                                                                                  jobjectArray paths, jobjectArray ids,
                                                                                  jlongArray sizes) {
  auto folder = std::make_shared<ChosenFolder>();
  jlong* size = env->GetLongArrayElements(sizes, nullptr);
  for (jsize i = 0; i < env->GetArrayLength(paths); ++i) {
    folder->Add(ToString(env, paths, i), ToString(env, ids, i), size[i]);
  }
  env->ReleaseLongArrayElements(sizes, size, JNI_ABORT);
  g_chosen_folder = std::move(folder);
}

/** Waits until the game wants a document, and returns its id. */
extern "C" JNIEXPORT jstring JNICALL Java_local_nfsshift_recomp_GameFiles_awaitWanted(JNIEnv* env, jclass) {
  std::unique_lock lock(g_mutex);
  g_changed.wait(lock, [] { return g_wanted != nullptr; });
  return env->NewStringUTF(g_wanted->c_str());
}

/** The answer to awaitWanted: a file descriptor that the game closes, or -1. */
extern "C" JNIEXPORT void JNICALL Java_local_nfsshift_recomp_GameFiles_setOpened(JNIEnv*, jclass, jint descriptor) {
  std::lock_guard lock(g_mutex);
  g_opened = descriptor;
  g_wanted = nullptr;
  g_changed.notify_all();
}
