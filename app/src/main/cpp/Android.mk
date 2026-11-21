LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)

LOCAL_MODULE := ayan_codec
LOCAL_SRC_FILES := codec_core.cpp
LOCAL_LDLIBS := -lz
LOCAL_CPPFLAGS := -std=c++17 -fvisibility=hidden -ffunction-sections -fdata-sections -Os -fno-rtti -fno-exceptions
LOCAL_LDFLAGS := -Wl,--gc-sections -Wl,--exclude-libs,ALL

include $(BUILD_SHARED_LIBRARY)
