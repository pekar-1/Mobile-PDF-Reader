package com.example.pdf_reader.pdfium.jni

internal object TocNative {
    // Each entry is "depth:page:title", page = -1 when it points nowhere.
    @JvmStatic external fun nativeGetToc(documentHandle: Long): Array<String>
}
