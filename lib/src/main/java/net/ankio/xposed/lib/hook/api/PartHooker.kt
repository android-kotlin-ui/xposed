/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.lib.hook.api

import net.ankio.xposed.lib.hook.utils.AppRuntime

abstract class PartHooker {

    protected val manifest by lazy { AppRuntime.manifest }

    open fun hook() {}
}
