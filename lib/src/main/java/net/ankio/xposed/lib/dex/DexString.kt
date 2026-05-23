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

package net.ankio.xposed.lib.dex

import org.jf.dexlib2.dexbacked.DexBackedClassDef
import org.jf.dexlib2.dexbacked.DexBackedMethod
import org.jf.dexlib2.iface.instruction.ReferenceInstruction
import org.jf.dexlib2.iface.reference.StringReference
import java.lang.reflect.Executable

/**
 * 提取类中所有方法字节码里出现的字符串常量。
 *
 * 遍历该类每个方法的 `const-string` 指令并去重。
 *
 * @return 字符串常量集合
 */
fun DexBackedClassDef.getStrings(): Set<String> {
    val strings = linkedSetOf<String>()
    methods.forEach { method ->
        strings.addAll(method.getStrings())
    }
    return strings
}

/**
 * 提取单个方法字节码中的字符串常量。
 *
 * 仅扫描 `const-string` / `const-string/jumbo` 类指令引用的字符串。
 *
 * @return 该方法内出现的字符串常量集合
 */
fun DexBackedMethod.getStrings(): Set<String> {
    val strings = linkedSetOf<String>()
    val methodImpl = implementation ?: return strings
    for (instruction in methodImpl.instructions) {
        if (!instruction.opcode.name.contains("const-string")) continue
        if (instruction !is ReferenceInstruction) continue
        val reference = instruction.reference
        if (reference is StringReference) {
            strings.add(reference.string)
        }
    }
    return strings
}

/**
 * 根据反射得到的 [method]，在 dex 中定位对应方法并提取其字符串常量。
 *
 * 通过方法名（构造函数为 `<init>`）、参数类型与返回值类型进行精确匹配，
 * 避免同名重载方法之间的字符串混淆。
 *
 * @param method 反射获取的方法或构造函数
 * @return 匹配到的 dex 方法中的字符串常量集合
 */
fun DexBackedClassDef.getMethodStrings(method: Executable): Set<String> {
    val dexName = if (method is java.lang.reflect.Constructor<*>) "<init>" else method.name
    val strings = linkedSetOf<String>()
    for (dexMethod in methods) {
        if (dexMethod.name != dexName) continue
        if (!dexMethod.matchesReflectMethod(method)) continue
        strings.addAll(dexMethod.getStrings())
    }
    return strings
}

/**
 * 判断 dex 方法与反射 [method] 是否具有相同签名。
 *
 * @param method 反射方法或构造函数
 * @return 参数列表与返回值（构造函数忽略返回值）是否一致
 */
private fun DexBackedMethod.matchesReflectMethod(method: Executable): Boolean {
    val reflectParams = method.parameterTypes
    if (parameterTypes.size != reflectParams.size) return false
    if (parameterTypes.mapIndexed { index, param ->
            dexTypeToJava(param) == reflectParams[index].name
        }.any { !it }) {
        return false
    }
    if (method is java.lang.reflect.Constructor<*>) return true
    return dexTypeToJava(returnType) == (method as java.lang.reflect.Method).returnType.name
}
