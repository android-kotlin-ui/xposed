/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.ankio.xposed.lib.bridge;

import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.ExceptionMode;
import io.github.libxposed.api.XposedInterface.HookHandle;
import io.github.libxposed.api.XposedInterface.Invoker;

/** 用新版拦截器链实现旧版 XposedBridge 的 before / after 语义 */
public final class XposedBridge {
    /** 模块加载时由 {@link XposedEntry} 写入 */
    static XposedInterface framework;

    private XposedBridge() {
    }

    public static HookHandle hookMethod(Member method, MethodHook callback) {
        // 回调自身的异常在 MethodHook.intercept 里处理；必须用 PASSTHROUGH，否则 param.throwable 会被框架吞掉
        return framework.hook((Executable) method)
                .setExceptionMode(ExceptionMode.PASSTHROUGH)
                .intercept(callback);
    }

    /** 跳过所有 Hook 执行原方法 */
    public static Object invokeOriginalMethod(Member method, Object thisObject, Object[] args)
            throws IllegalAccessException, InvocationTargetException {
        Invoker<?, ?> invoker = method instanceof Method
                ? framework.getInvoker((Method) method)
                : framework.getInvoker((Constructor<?>) method);
        return invoker.setType(Invoker.Type.ORIGIN).invoke(thisObject, args);
    }

    // tag 传 null 用框架自己的标签：Vector 只把它收进管理器的模块日志，自定义标签会丢
    public static void log(String text) {
        framework.log(Log.INFO, null, text);
    }

    public static void log(Throwable t) {
        framework.log(Log.ERROR, null, String.valueOf(t.getMessage()), t);
    }
}
