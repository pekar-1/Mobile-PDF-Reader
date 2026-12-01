#include <jni.h>

#include <string>
#include <unordered_set>
#include <vector>

#include "common/jni_utils.h"
#include "common/native_document.h"
#include "common/pdfium_lock.h"
#include "fpdf_doc.h"
#include "modules.h"

namespace pdfjni {
namespace {

constexpr const char* kClass = "com/example/pdf_reader/pdfium/jni/TocNative";

// Limits for broken files: very deep or huge outlines are cut, not crashed on.
constexpr int kMaxDepth = 32;
constexpr size_t kMaxEntries = 10000;

struct TocItem {
    int depth;
    int pageIndex;
    std::u16string title;
};

// -1 when the bookmark points nowhere in this document (e.g. a web link).
int destPage(FPDF_DOCUMENT document, FPDF_BOOKMARK bookmark) {
    FPDF_DEST dest = FPDFBookmark_GetDest(document, bookmark);
    if (dest == nullptr) {
        FPDF_ACTION action = FPDFBookmark_GetAction(bookmark);
        if (action != nullptr && FPDFAction_GetType(action) == PDFACTION_GOTO) {
            dest = FPDFAction_GetDest(document, action);
        }
    }
    return dest != nullptr ? FPDFDest_GetDestPageIndex(document, dest) : -1;
}

// Length is in bytes of UTF-16LE, including the terminator.
std::u16string title(FPDF_BOOKMARK bookmark) {
    const unsigned long bytes = FPDFBookmark_GetTitle(bookmark, nullptr, 0);
    if (bytes <= 2) return {};
    std::vector<unsigned short> buffer(bytes / 2, 0);
    FPDFBookmark_GetTitle(bookmark, buffer.data(), bytes);
    return std::u16string(buffer.begin(), buffer.end() - 1);
}

void collect(FPDF_DOCUMENT document, FPDF_BOOKMARK parent, int depth,
             std::vector<TocItem>& out, std::unordered_set<FPDF_BOOKMARK>& seen) {
    if (depth >= kMaxDepth) return;
    for (FPDF_BOOKMARK bookmark = FPDFBookmark_GetFirstChild(document, parent);
         bookmark != nullptr && out.size() < kMaxEntries;
         bookmark = FPDFBookmark_GetNextSibling(document, bookmark)) {
        if (!seen.insert(bookmark).second) return;  // Broken file with a loop.
        out.push_back({depth, destPage(document, bookmark), title(bookmark)});
        collect(document, bookmark, depth + 1, out, seen);
    }
}

// Flat list in reading order, each entry "depth:page:title".
jobjectArray getToc(JNIEnv* env, jclass, jlong documentHandle) {
    PDFIUM_LOCK();
    FPDF_DOCUMENT document = requireDocument(env, documentHandle);
    if (document == nullptr) return nullptr;

    std::vector<TocItem> items;
    std::unordered_set<FPDF_BOOKMARK> seen;
    collect(document, nullptr, 0, items, seen);

    jclass stringClass = env->FindClass("java/lang/String");
    if (stringClass == nullptr) return nullptr;
    jobjectArray result =
        env->NewObjectArray(static_cast<jsize>(items.size()), stringClass, nullptr);
    env->DeleteLocalRef(stringClass);
    if (result == nullptr) return nullptr;

    for (size_t i = 0; i < items.size(); ++i) {
        const std::string prefix = std::to_string(items[i].depth) + ":" +
                                   std::to_string(items[i].pageIndex) + ":";
        std::u16string text(prefix.begin(), prefix.end());
        text += items[i].title;
        jstring value = env->NewString(reinterpret_cast<const jchar*>(text.data()),
                                       static_cast<jsize>(text.size()));
        if (value == nullptr) return nullptr;
        env->SetObjectArrayElement(result, static_cast<jsize>(i), value);
        env->DeleteLocalRef(value);
    }
    return result;
}

const JNINativeMethod kMethods[] = {
    {"nativeGetToc", "(J)[Ljava/lang/String;", reinterpret_cast<void*>(getToc)},
};

}  // namespace

bool registerToc(JNIEnv* env) {
    return registerNatives(env, kClass, kMethods,
                           static_cast<int>(sizeof(kMethods) / sizeof(kMethods[0])));
}

}  // namespace pdfjni
