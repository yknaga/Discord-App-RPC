/*
 *
 *  ******************************************************************
 *  *  * Copyright (C) 2022
 *  *  * RpcRepositoryImpl.kt is part of Rpc
 *  *  *  and can not be copied and/or distributed without the express
 *  *  * permission of yzziK(Vaibhav)
 *  *  *****************************************************************
 *
 *
 */

package com.my.rpc.data.repository

import com.my.rpc.data.remote.ApiService
import com.my.rpc.data.remote.ImgurApiService
import com.my.rpc.data.rpc.Constants
import com.my.rpc.data.rpc.PlayStoreIcon
import com.my.rpc.data.utils.toAttachmentAsset
import com.my.rpc.data.utils.toExternalAsset
import com.my.rpc.data.utils.toImageURL
import com.my.rpc.domain.model.Contributor
import com.my.rpc.domain.model.user.User
import com.my.rpc.domain.repository.RpcRepository
import com.my.rpc.preference.Prefs
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import java.io.File
import java.util.Locale
import javax.inject.Inject

class RpcRepositoryImpl @Inject constructor(
    private val api: ApiService,
    private val imgurApi: ImgurApiService,
) : RpcRepository {

    override suspend fun getImage(url: String): String? {
        return if (Prefs[Prefs.USE_IMGUR, false]) {
            imgurApi.getImage(url, Prefs[Prefs.TOKEN]).getOrNull()?.toExternalAsset()
        } else {
            api.getImage(url).getOrNull()?.toAttachmentAsset()
        }
    }

    override suspend fun uploadImage(file: File): String? {
        return if (Prefs[Prefs.USE_IMGUR, false]) {
            imgurApi.uploadImage(file, Prefs[Prefs.IMGUR_CLIENT_ID, Constants.IMGUR_CLIENT_ID])
                .getOrNull()?.toImageURL()?.let { this.getImage(it) }
        } else {
            api.uploadImage(file).getOrNull()?.toAttachmentAsset()
        }
    }

    override suspend fun getPlayStoreIcon(packageName: String): String? = runCatching {
        val locale = Locale.getDefault()
        val language = locale.language.ifEmpty { "en" }
        val country = locale.country.ifEmpty { "US" }
        val response = api.getPlayStorePage(packageName, language, country)
            .getOrNull() ?: return null
        if (response.status != HttpStatusCode.OK) return null
        val iconUrl = PlayStoreIcon.parseIconUrl(response.bodyAsText()) ?: return null
        // Convert to an mp:external link through Discord's own
        // external-assets endpoint so the icon is not uploaded anywhere;
        // fall back to the default image proxy if that fails.
        return imgurApi.getImage(iconUrl, Prefs[Prefs.TOKEN])
            .getOrNull()?.toExternalAsset()
            ?: api.getImage(iconUrl).getOrNull()?.toAttachmentAsset()
    }.getOrNull()

    override suspend fun getUser(userid: String): User {
        return api.getUser(userid).getOrNull()?.body() ?: User()
    }

    override suspend fun getContributors(): List<Contributor> {
        return api.getContributors().getOrNull()?.body() ?: emptyList()
    }
}