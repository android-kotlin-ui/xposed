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

import io.github.libxposed.api.XposedInterface

typealias Unhook = XposedInterface.HookHandle

/**
 * 当前安装的是不是新版（libxposed）包：modern 返回 `true`，legacy 返回 `false`。
 *
 * 任何进程都能调用，包括没有框架的宿主自身进程。只说明包的版本，不代表模块已激活。
 */
fun isModernXposed(): Boolean = true
