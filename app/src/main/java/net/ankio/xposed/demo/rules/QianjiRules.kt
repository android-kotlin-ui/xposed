/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.demo.rules

import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.dex.model.ClazzField
import net.ankio.xposed.lib.dex.model.ClazzMethod

/** 钱迹 Hook 规则（从 QianjiHooker.kt 复制）。 */
object QianjiRules {
    object AutoTaskLogModel {
        val rule = Clazz(
            name = "AutoTaskLogModel",
            nameRule = "com.mutangtech.qianji.data.model.AutoTaskLog",
        )
    }

    object LoanInfoModel {
        val rule = Clazz(name = "LoanInfoModel", nameRule = "com.mutangtech.qianji.asset.model.LoanInfo")
    }

    object QjAssetAccountModel {
        val rule = Clazz(nameRule = "com.mutangtech.qianji.data.model.AssetAccount", name = "QjAssetAccountModel")
    }

    object QjBillModel {
        val rule = Clazz(name = "QjBillModel", nameRule = "com.mutangtech.qianji.data.model.Bill")
    }

    object BillExtraModel {
        val rule = Clazz(
            name = "BillExtraModel",
            nameRule = "com.mutangtech.qianji.data.model.BillExtra",
        )
    }

    object QjBookModel {
        val rule = Clazz(name = "QjBookModel", nameRule = "com.mutangtech.qianji.data.model.Book")
    }

    object QjCategoryModel {
        val rule = Clazz(name = "QjCategoryModel", nameRule = "com.mutangtech.qianji.data.model.Category")
    }

    object QjTagModel {
        val rule = Clazz(name = "QjTagModel", nameRule = "com.mutangtech.qianji.data.model.Tag")
    }

    object UserModel {
        val rule = Clazz(
            name = "UserModel",
            nameRule = "^\\w{0,2}\\..+",
            type = "class",
            methods =
                listOf(
                    ClazzMethod(
                        name = "isLogin",
                        returnType = "boolean",
                    ),
                    ClazzMethod(
                        name = "isVip",
                        returnType = "boolean",
                    ),
                    ClazzMethod(
                        name = "isSuperVIP",
                        returnType = "boolean",
                    ),
                ),
        )
    }

    object MainActivity {
        val rule = Clazz(
            name = "MainActivity",
            nameRule = "com.mutangtech.qianji.ui.main.MainActivity"
        )
    }

    object MainDrawerLayout {
        val rule = Clazz(
            name = "MainDrawerLayout",
            nameRule = "com.mutangtech.qianji.ui.maindrawer.MainDrawerLayout"
        )
    }

    object AddBillIntentAct {
        val rule = Clazz(
            name = "AddBillIntentAct",
            nameRule = "com.mutangtech.qianji.bill.auto.AddBillIntentAct",
            type = "class",
            methods =
                listOf(
                    ClazzMethod(
                        findName = "insertAutoTask",
                        parameters =
                            listOf(
                                ClazzField(
                                    type = "java.lang.String",
                                ),
                                ClazzField(
                                    type = "com.mutangtech.qianji.data.model.AutoTaskLog",
                                ),
                            ),
                        regex = "^\\w{2}$",
                    ),
                    ClazzMethod(
                        findName = "doIntent",
                        parameters =
                            listOf(
                                ClazzField(
                                    type = "android.content.Intent",
                                ),
                            ),
                        regex = "^\\w{2}$",
                        strings = listOf(
                            "intent-data:",
                            "auto_task_last_time",
                            "getString(...)",
                        ),
                    )
                )
        )
    }

    object AssetPreviewPresenterImpl {
        val rule = Clazz(name = "AssetPreviewPresenterImpl", nameRule = "com.mutangtech.qianji.asset.account.mvp.AssetPreviewPresenterImpl")
    }

    object BookManagerImpl {
        val rule = Clazz(
        name = "BookManagerImpl",
        nameRule = "^\\w{0,2}\\..+",
        type = "class",
        methods = listOf(
            ClazzMethod(
                name = "isFakeDefaultBook",
                returnType = "boolean",
                parameters = listOf(
                    ClazzField(type = "com.mutangtech.qianji.data.model.Book"),
                ),
            ),
            ClazzMethod(
                name = "getAllBooks",
                returnType = "java.util.List",
            ),
        ),
    )
    }

    object BxPresenterImpl {
        val rule = Clazz(name = "BxPresenterImpl", nameRule = "com.mutangtech.qianji.bill.baoxiao.BxPresenterImpl")
    }

    object CateInitPresenterImpl {
        val rule = Clazz(
        name = "CateInitPresenterImpl",
        nameRule = "com.mutangtech.qianji.bill.add.category.CateInitPresenterImpl",
    )
    }

    object RefundPresenterImpl {
        val rule = Clazz(name = "RefundPresenterImpl", nameRule = "com.mutangtech.qianji.bill.refund.RefundPresenterImpl")
    }

    object SearchPresenterImpl {
        val rule = Clazz(name = "SearchPresenterImpl", nameRule = "com.mutangtech.qianji.bill.search.SearchPresenterImpl")
    }

    object GetCategoryListInterface {
        val rule = Clazz(
            name = "GetCategoryListInterface",
            nameRule = "^\\w{0,2}\\..+",
            type = "interface",
            methods = listOf(
                ClazzMethod(
                    name = "onGetCategoryList",
                    returnType = "void",
                    parameters = listOf(
                        ClazzField(type = "java.util.List"),
                        ClazzField(type = "java.util.List"),
                        ClazzField(type = "boolean"),
                    ),
                ),
            ),
        )
    }

    object TimeRecordUtils {
        val rule = Clazz(
            name = "TimeRecordUtils",
            nameRule = "^\\w{0,2}\\..+",
            type = "class",
            methods =
                listOf(
                    ClazzMethod(
                        name = "timeoutApp",
                        returnType = "boolean",
                    ),
                    ClazzMethod(
                        name = "timeoutUser",
                        returnType = "boolean",
                    ),
                    ClazzMethod(
                        name = "setTimeOutApp",
                        returnType = "boolean",
                    ),
                ),
        )
    }

    object BroadcastUtils {
        val rule = Clazz(
            name = "BroadcastUtils",
            nameRule = "^\\w{0,2}\\..+",
            type = "class",
            methods =
                listOf(
                    ClazzMethod(
                        name = "onAddBill",
                        returnType = "void",
                        parameters = listOf(
                            ClazzField(
                                type = "com.mutangtech.qianji.data.model.Bill"
                            ),
                            ClazzField(
                                type = "boolean"
                            )
                        )
                    ),
                ),
            strings = listOf(
                "com.free2017.broadcast.asset.changed.local",
                "com.free2017.broadcast.asset.changed_single",
                "BillDataHelper",
                "com.free2017.broadcast.bill.submit"
            )
        )
    }

    object AssetDbHelper {
        val rule = Clazz(
            name = "AssetDbHelper",
            nameRule = "com.mutangtech.qianji.data.db.\\w+.\\w+",
            type = "class",
            methods =
                listOf(
                    ClazzMethod(
                        name = "insertOrReplace",
                        returnType = "boolean",
                    ),
                    ClazzMethod(
                        name = "saveLoanList",
                        returnType = "boolean",
                    ),
                    ClazzMethod(
                        name = "updateOrders",
                        returnType = "boolean",
                    ),
                ),
        )
    }

    object BillDbHelper {
        val rule = Clazz(
            name = "BillDbHelper",
            nameRule = "com.mutangtech.qianji.data.db.dbhelper.\\w+",
            type = "class",
            methods =
                listOf(
                    ClazzMethod(
                        name = "saveOrUpdateBill",
                        returnType = "boolean",
                    ),
                    ClazzMethod(
                        name = "saveSyncedResult",
                        returnType = "void",
                    ),
                ),
        )
    }

    object AssetsFilter {
        val rule = Clazz(name = "AssetsFilter", nameRule = "com.mutangtech.qianji.filter.filters.AssetsFilter")
    }

    object BillFlagFilter {
        val rule = Clazz(name = "BillFlagFilter", nameRule = "com.mutangtech.qianji.filter.filters.BillFlagFilter")
    }

    object BookFilter {
        val rule = Clazz(name = "BookFilter", nameRule = "com.mutangtech.qianji.filter.filters.BookFilter")
    }

    object DataFilter {
        val rule = Clazz(name = "DataFilter", nameRule = "com.mutangtech.qianji.filter.filters.DateFilter")
    }

    object ImageFilter {
        val rule = Clazz(name = "ImageFilter", nameRule = "com.mutangtech.qianji.filter.filters.ImageFilter")
    }

    object MoneyFilter {
        val rule = Clazz(name = "MoneyFilter", nameRule = "com.mutangtech.qianji.filter.filters.MoneyFilter")
    }

    object PlatformFilter {
        val rule = Clazz(name = "PlatformFilter", nameRule = "com.mutangtech.qianji.filter.filters.PlatformFilter")
    }

    object SortFilter {
        val rule = Clazz(name = "SortFilter", nameRule = "com.mutangtech.qianji.filter.filters.SortFilter")
    }

    object TagsFilter {
        val rule = Clazz(name = "TagsFilter", nameRule = "com.mutangtech.qianji.filter.filters.TagsFilter")
    }

    object TypesFilter {
        val rule = Clazz(name = "TypesFilter", nameRule = "com.mutangtech.qianji.filter.filters.TypesFilter")
    }

    object BaseSubmitAssetPresenterImpl {
        val rule = Clazz(name = "BaseSubmitAssetPresenterImpl", nameRule = "com.mutangtech.qianji.asset.submit.mvp.BaseSubmitAssetPresenterImpl")
    }

    object ViewInterface {
        val rule = Clazz(
            name = "ViewInterface",
            nameRule = "com.mutangtech.qianji.asset.submit.mvp\\..+",
            type = "interface",
            methods = listOf(
                ClazzMethod(name = "getContext", returnType = "android.content.Context"),
                ClazzMethod(name = "init", returnType = "void"),
                ClazzMethod(name = "onActivityResult", returnType = "void"),
                ClazzMethod(name = "onAdd", returnType = "void"),
                ClazzMethod(name = "onChangeBaseCurrency", returnType = "void"),
                ClazzMethod(name = "onEdit", returnType = "void"),
                ClazzMethod(name = "onSubmitFinished", returnType = "void"),
                ClazzMethod(name = "setPresenter", returnType = "void"),
            ),
        )
    }

    object TagRefreshPresenterImpl {
        val rule = Clazz(name = "TagRefreshPresenterImpl", nameRule = "com.mutangtech.qianji.tag.TagRefreshPresenterImpl")
    }

    object SyncClazz {
        val rule = Clazz(
            name = "SyncClazz",
            nameRule = "^\\w{0,2}\\..+",
            type = "class",
            methods = listOf(
                ClazzMethod(
                    name = "startSync",
                    returnType = "boolean",
                    parameters = listOf(
                        ClazzField(type = "android.content.Context"),
                    ),
                ),
                ClazzMethod(
                    name = "startPush",
                    returnType = "void",
                    parameters = listOf(
                        ClazzField(type = "android.content.Context"),
                    ),
                ),
                ClazzMethod(
                    name = "stop",
                    returnType = "void",
                ),
                ClazzMethod(
                    name = "getBookLastSyncTimes",
                    returnType = "com.google.gson.JsonObject",
                ),
                ClazzMethod(
                    name = "getUnPushCount",
                    returnType = "long",
                    parameters = listOf(
                        ClazzField(type = "boolean"),
                    ),
                ),
                ClazzMethod(
                    name = "deleteBook",
                    returnType = "void",
                    parameters = listOf(
                        ClazzField(type = "long"),
                    ),
                ),
                ClazzMethod(
                    name = "isSyncing",
                    returnType = "boolean",
                ),
            ),
        )
    }

    object CurrencyExtraModel {
        val rule = Clazz(
            name = "CurrencyExtraModel",
            nameRule = "com.mutangtech.qianji.data.model.CurrencyExtra",
        )
    }
    val all: List<Clazz> = listOf(
            AutoTaskLogModel.rule,
            LoanInfoModel.rule,
            QjAssetAccountModel.rule,
            QjBillModel.rule,
            BillExtraModel.rule,
            QjBookModel.rule,
            QjCategoryModel.rule,
            QjTagModel.rule,
            UserModel.rule,
            MainActivity.rule,
            MainDrawerLayout.rule,
            AddBillIntentAct.rule,
            AssetPreviewPresenterImpl.rule,
            BookManagerImpl.rule,
            BxPresenterImpl.rule,
            CateInitPresenterImpl.rule,
            RefundPresenterImpl.rule,
            SearchPresenterImpl.rule,
            GetCategoryListInterface.rule,
            TimeRecordUtils.rule,
            BroadcastUtils.rule,
            AssetDbHelper.rule,
            BillDbHelper.rule,
            AssetsFilter.rule,
            BillFlagFilter.rule,
            BookFilter.rule,
            DataFilter.rule,
            ImageFilter.rule,
            MoneyFilter.rule,
            PlatformFilter.rule,
            SortFilter.rule,
            TagsFilter.rule,
            TypesFilter.rule,
            BaseSubmitAssetPresenterImpl.rule,
            ViewInterface.rule,
            TagRefreshPresenterImpl.rule,
            SyncClazz.rule,
            CurrencyExtraModel.rule
    )
}
