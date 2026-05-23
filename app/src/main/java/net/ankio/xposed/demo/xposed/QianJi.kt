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

package net.ankio.xposed.demo.xposed

import net.ankio.xposed.demo.rules.QianjiRules
import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.hook.api.PartHooker

class QianJi : HookerManifest(){
    override val packageName: String
        get() = "com.mutangtech.qianji"
    override val appName: String
        get() = "钱"

    override fun hookLoadPackage() {

    }

    override var partHookers: MutableList<PartHooker>
        get() = mutableListOf<PartHooker>()
        set(value) {}
    override var rules: MutableList<Clazz>
        get() = QianjiRules.all as MutableList<Clazz>
        set(value) {}
}