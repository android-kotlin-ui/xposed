/*
 * Copyright (C) 2025 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-3.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *   limitations under the License.
 */

package net.ankio.xposed.lib.hook.utils

import android.security.NetworkSecurityPolicy
import net.ankio.xposed.lib.bridge.XposedHelpers

/**
 * 目标应用网络安全策略调整工具。
 *
 * 部分被 Hook 应用默认禁止明文 HTTP；确实需要时由模块自行调用 [allowCleartextTraffic]，框架不会自动放开。
 */
object NetSecurityUtils {

    /**
     * 若当前进程不允许明文流量，则反射调用 `setCleartextTrafficPermitted(true)`。
     *
     * 仅在 [NetworkSecurityPolicy.isCleartextTrafficPermitted] 为 `false` 时生效。
     */
    fun allowCleartextTraffic() {
        val policy = NetworkSecurityPolicy.getInstance()
        if (policy != null && !policy.isCleartextTrafficPermitted) {
            XposedHelpers.callMethod(policy, "setCleartextTrafficPermitted", true)
        }
    }
}
