#pragma once

#include <memory>

#include <rex/filesystem/file_system_provider.h>

/** The folder the player chose with Android's picker, null when they chose none. GameFiles.java hands it over. */
std::shared_ptr<rex::filesystem::IFileSystemProvider> GetChosenGameFiles();
