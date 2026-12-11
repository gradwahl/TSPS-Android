#include <jni.h>
#include <vector>
#include <string>
#include <android/log.h>
#include <unistd.h>
namespace node { int Start(int argc, char** argv); }
extern "C" JNIEXPORT jint JNICALL Java_app_tsps_mobile_WorldService_runNode(JNIEnv* env,jclass,jstring directory,jstring entry,jstring session) {
  auto str=[&](jstring s){const char* p=env->GetStringUTFChars(s,nullptr);std::string out(p);env->ReleaseStringUTFChars(s,p);return out;};
  std::string dir=str(directory);
  if(chdir(dir.c_str())!=0)return 125;
  std::vector<std::string> values={"node","--max-old-space-size=1536",str(entry),dir,str(session)};
  // Node can mutate argv, and some platforms expect argv bytes in one allocation.
  size_t total=0;for(auto& s:values)total+=s.size()+1;
  std::vector<char> bytes(total);std::vector<char*> argv;size_t pos=0;
  for(auto& s:values){argv.push_back(bytes.data()+pos);s.copy(bytes.data()+pos,s.size());pos+=s.size()+1;}
  argv.push_back(nullptr);
  return node::Start(static_cast<int>(values.size()),argv.data());
}
