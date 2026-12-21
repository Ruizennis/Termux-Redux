REDUX_PKG ?= com.reduxD
LOCAL_PATH:= $(call my-dir)
include $(CLEAR_VARS)
LOCAL_MODULE := libtermux-bootstrap
LOCAL_SRC_FILES := termux-bootstrap-zip.S termux-bootstrap.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := redux_deb_hook
LOCAL_MODULE_FILENAME := libredux_deb_hook
LOCAL_MODULE_SUFFIX := .so
LOCAL_SRC_FILES := redux_deb_hook.c
LOCAL_LDLIBS := -lz
LOCAL_CFLAGS := -std=c11 -Wall -Wextra -Werror -Os -fno-stack-protector -DREDUX_PKG=\"$(REDUX_PKG)\"
include $(BUILD_EXECUTABLE)

include $(CLEAR_VARS)
LOCAL_MODULE := redux_bridge
LOCAL_MODULE_FILENAME := libredux_bridge
LOCAL_MODULE_SUFFIX := .so
LOCAL_SRC_FILES := redux_bridge.c
LOCAL_CFLAGS := -std=c11 -Wall -Wextra -Werror -Os -fno-stack-protector -DREDUX_PKG=\"$(REDUX_PKG)\"
include $(BUILD_EXECUTABLE)
