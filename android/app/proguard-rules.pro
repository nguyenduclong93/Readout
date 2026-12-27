# sherpa-onnx: mã C++ đọc các trường cấu hình theo tên qua JNI, không được đổi tên/xoá.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.brotli.**
-dontwarn org.tukaani.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.objectweb.asm.**
# Giọng VieNeu: hàm native gọi qua JNI theo tên lớp, không được đổi tên
-keep class vn.docto.app.vieneu.VieNeuBridge { *; }
