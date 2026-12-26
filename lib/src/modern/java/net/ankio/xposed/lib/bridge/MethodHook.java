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

import io.github.libxposed.api.XposedInterface.Chain;
import io.github.libxposed.api.XposedInterface.Hooker;

/**
 * 与旧版 XC_MethodHook 同名同语义的回调。
 *
 * 必须由本类直接实现 {@link Hooker}，不能改用 lambda：libxposed 是 compileOnly，R8 看不到这个接口，
 * 会把 lambda 的 intercept 当成无人调用而删掉，目标进程随即 AbstractMethodError 崩溃。
 */
public abstract class MethodHook implements Hooker {
    public void beforeHookedMethod(MethodHookParam param) throws Throwable {
    }

    public void afterHookedMethod(MethodHookParam param) throws Throwable {
    }

    @Override
    public final Object intercept(Chain chain) throws Throwable {
        MethodHookParam param =
                new MethodHookParam(chain.getExecutable(), chain.getThisObject(), chain.getArgs().toArray(new Object[0]));

        try {
            beforeHookedMethod(param);
        } catch (Throwable t) {
            XposedBridge.log(t);
            param.setResult(null);
            param.returnEarly = false;
        }

        if (!param.returnEarly) {
            try {
                param.setResult(chain.proceed(param.args));
            } catch (Throwable t) {
                param.setThrowable(t);
            }
        }

        Object result = param.getResult();
        Throwable throwable = param.getThrowable();
        try {
            afterHookedMethod(param);
        } catch (Throwable t) {
            XposedBridge.log(t);
            if (throwable == null) param.setResult(result);
            else param.setThrowable(throwable);
        }
        return param.getResultOrThrowable();
    }
}
