#include <cstdio>
#include <string>
#include <vector>
#include <rex/cli.h>
int main(int argc, char** argv) {
  std::printf("start\n"); std::fflush(stdout);
  std::string s(100, 'x'); std::printf("string ok\n"); std::fflush(stdout);
  std::vector<std::string> v; v.emplace_back(s); v.emplace_back(argv[0]);
  std::printf("vec ok\n"); std::fflush(stdout);
  auto l = rex::CLIArgList::Parse(argc, argv);
  std::printf("parse ok\n"); std::fflush(stdout);
  char* a[] = {argv[0], (char*)"--title.game_root=/storage/emulated/0/Android/data/local.nfsshift.recomp/files/game", (char*)"--log.flush=true"};
  auto l2 = rex::CLIArgList::Parse(3, a);
  std::printf("parse2 ok\n");
}
