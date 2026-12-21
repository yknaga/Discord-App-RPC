/*
 *
 *  ******************************************************************
 *  *  * Copyright (C) 2022
 *  *  * RpcRepository.kt is part of Rpc
 *  *  *  and can not be copied and/or distributed without the express
 *  *  * permission of yzziK(Vaibhav)
 *  *  *****************************************************************
 *
 *
 */
package com.my.rpc.domain.repository

import com.my.rpc.domain.model.Contributor
import com.my.rpc.domain.model.user.User
import java.io.File

interface RpcRepository {
    suspend fun getImage(url: String): String?
    suspend fun uploadImage(file: File): String?

    /**
     * Resolves the Google Play listing icon for [packageName] to a
     * presence image link, or null when the app has no Play listing
     * (or the lookup fails), in which case callers fall back to
     * uploading the on-device icon.
     */
    suspend fun getPlayStoreIcon(packageName: String): String?

    suspend fun getUser(userid: String): User
    suspend fun getContributors(): List<Contributor>
}
