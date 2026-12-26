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

package net.ankio.xposed.lib.bridge

import de.robv.android.xposed.XC_MethodHook

/*
 * legacy（API 82）：全部直接指向框架自带的类，没有任何包装。
 * modern 源集在同一个包里提供同名实现，共用代码只引用这里的名字。
 */

typealias XposedBridge = de.robv.android.xposed.XposedBridge

typealias XposedHelpers = de.robv.android.xposed.XposedHelpers

typealias MethodHook = XC_MethodHook

typealias MethodHookParam = XC_MethodHook.MethodHookParam

typealias Unhook = XC_MethodHook.Unhook

/**
 * 当前安装的是不是新版（libxposed）包：modern 返回 `true`，legacy 返回 `false`。
 *
 * 任何进程都能调用，包括没有框架的宿主自身进程。只说明包的版本，不代表模块已激活。
 */
fun isModernXposed(): Boolean = false
