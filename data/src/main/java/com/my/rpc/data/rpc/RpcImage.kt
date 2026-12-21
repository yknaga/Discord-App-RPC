/*
 *
 *  ******************************************************************
 *  *  * Copyright (C) 2022
 *  *  * RpcImage.kt is part of Rpc
 *  *  *  and can not be copied and/or distributed without the express
 *  *  * permission of yzziK(Vaibhav)
 *  *  *****************************************************************
 *
 *
 */

package com.my.rpc.data.rpc

import android.content.Context
import android.graphics.Bitmap
import com.my.rpc.domain.repository.RpcRepository
import com.my.rpc.preference.Prefs
import com.my.rpc.data.utils.getAppInfo
import com.my.rpc.data.utils.toBitmap
import com.my.rpc.data.utils.toFile
import java.util.concurrent.ConcurrentHashMap

sealed class RpcImage {
    abstract suspend fun resolveImage(repository: RpcRepository): String?

    companion object {
        private var savedAppIcons: ConcurrentHashMap<String, SavedImageLink>? = null
        private var savedArtworks: ConcurrentHashMap<String, SavedImageLink>? = null

        @Synchronized
        fun getSavedAppIcons(): ConcurrentHashMap<String, SavedImageLink> {
            if (savedAppIcons == null) {
                savedAppIcons = ConcurrentHashMap(
                    SavedImageLinks.decode(Prefs[Prefs.SAVED_IMAGES, "{}"])
                )
            }
            return savedAppIcons!!
        }

        fun saveAppIcon(packageName: String, url: String) {
            val now = System.currentTimeMillis()
            val map = getSavedAppIcons()
            map[packageName] = SavedImageLink(url, now)
            val pruned = SavedImageLinks.prune(map, now)
            map.clear()
            map.putAll(pruned)
            Prefs[Prefs.SAVED_IMAGES] = SavedImageLinks.encode(map)
        }

        @Synchronized
        fun getSavedArtworks(): ConcurrentHashMap<String, SavedImageLink> {
            if (savedArtworks == null) {
                savedArtworks = ConcurrentHashMap(
                    SavedImageLinks.decode(Prefs[Prefs.SAVED_ARTWORK, "{}"])
                )
            }
            return savedArtworks!!
        }

        fun saveArtwork(schema: String, url: String) {
            val now = System.currentTimeMillis()
            val map = getSavedArtworks()
            map[schema] = SavedImageLink(url, now)
            val pruned = SavedImageLinks.prune(map, now)
            map.clear()
            map.putAll(pruned)
            Prefs[Prefs.SAVED_ARTWORK] = SavedImageLinks.encode(map)
        }

        fun clearCache() {
            savedAppIcons = null
            savedArtworks = null
        }
    }

    class DiscordImage(val image: String) : RpcImage() {
        override suspend fun resolveImage(repository: RpcRepository): String {
            return "mp:${image}"
        }
    }

    class ExternalImage(val image: String) : RpcImage() {
        override suspend fun resolveImage(repository: RpcRepository): String? {
            return repository.getImage(image)
        }
    }

    class ApplicationIcon(val packageName: String, private val context: Context) : RpcImage() {
        override suspend fun resolveImage(repository: RpcRepository): String? {
            // Saved links expire (see SavedImageLink), so a stale entry is
            // re-uploaded instead of being reused until the user manually
            // deletes all saved links.
            return SavedImageLinks.resolve(
                saved = getSavedAppIcons()[packageName],
                now = System.currentTimeMillis(),
            ) {
                retrieveImageFromApi(packageName, context, repository)
            }
        }

        private suspend fun retrieveImageFromApi(
            packageName: String,
            context: Context,
            repository: RpcRepository,
        ): String? {
            val applicationInfo = context.getAppInfo(packageName)
            // Without a bitmap there is nothing to upload; uploading the
            // leftover Temp.png from a previous image would show the
            // wrong icon.
            val bitmap = applicationInfo.toBitmap(context) ?: return null
            val response = repository.uploadImage(bitmap.toFile(context, "image"))
            response?.let {
                saveAppIcon(packageName, it)
            }
            return response
        }
    }

    class BitmapImage(
        private val context: Context,
        val bitmap: Bitmap?,
        private val packageName: String,
        val title: String,
    ) : RpcImage() {
        override suspend fun resolveImage(repository: RpcRepository): String? {
            val schema = "${this.packageName}:${this.title}"
            return SavedImageLinks.resolve(
                saved = getSavedArtworks()[schema],
                now = System.currentTimeMillis(),
            ) {
                val currentBitmap = bitmap ?: return@resolve null
                val result = repository.uploadImage(currentBitmap.toFile(this.context, "art"))
                result?.let {
                    saveArtwork(schema, it)
                }
                result
            }
        }
    }
}
