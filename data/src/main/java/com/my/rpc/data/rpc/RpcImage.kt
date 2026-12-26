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
        private var savedPlayIcons: ConcurrentHashMap<String, SavedImageLink>? = null

        // Packages whose Play lookup failed recently (not on Play, or a
        // network error). Kept in memory only, so a process restart
        // retries; without this, every presence update for a sideloaded
        // app would re-fetch its (404) Play page first.
        private val failedPlayLookups = ConcurrentHashMap<String, Long>()
        private const val PLAY_FAILURE_RETRY_MS: Long = 24L * 60 * 60 * 1000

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

        @Synchronized
        fun getSavedPlayIcons(): ConcurrentHashMap<String, SavedImageLink> {
            if (savedPlayIcons == null) {
                savedPlayIcons = ConcurrentHashMap(
                    SavedImageLinks.decode(Prefs[Prefs.SAVED_PLAY_ICONS, "{}"])
                )
            }
            return savedPlayIcons!!
        }

        fun savePlayIcon(packageName: String, url: String) {
            val now = System.currentTimeMillis()
            val map = getSavedPlayIcons()
            map[packageName] = SavedImageLink(url, now)
            val pruned = SavedImageLinks.prune(
                map,
                now,
                retentionMs = SavedImageLinks.PLAY_MAX_AGE_MS,
            )
            map.clear()
            map.putAll(pruned)
            Prefs[Prefs.SAVED_PLAY_ICONS] = SavedImageLinks.encode(map)
        }

        fun clearCache() {
            savedAppIcons = null
            savedArtworks = null
            savedPlayIcons = null
            failedPlayLookups.clear()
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
            val now = System.currentTimeMillis()

            // Prefer the Play Store listing icon: it is hosted on
            // Google's CDN, so nothing is uploaded and the link does
            // not expire like an uploaded attachment URL.
            val savedPlayIcon = getSavedPlayIcons()[packageName]
            if (savedPlayIcon != null &&
                SavedImageLinks.isFresh(savedPlayIcon, now, SavedImageLinks.PLAY_MAX_AGE_MS)
            ) {
                return savedPlayIcon.url
            }
            val lastFailure = failedPlayLookups[packageName]
            if (lastFailure == null || now - lastFailure >= PLAY_FAILURE_RETRY_MS) {
                val playIcon = repository.getPlayStoreIcon(packageName)
                if (playIcon != null) {
                    failedPlayLookups.remove(packageName)
                    savePlayIcon(packageName, playIcon)
                    return playIcon
                }
                failedPlayLookups[packageName] = now
                // A stale Play link most likely still resolves; prefer
                // it over uploading when the refresh just failed.
                if (savedPlayIcon != null) return savedPlayIcon.url
            } else if (savedPlayIcon != null) {
                return savedPlayIcon.url
            }

            // Fall back to uploading the on-device icon. Saved upload
            // links expire (see SavedImageLink), so a stale entry is
            // re-uploaded instead of being reused until the user
            // manually deletes all saved links.
            return SavedImageLinks.resolve(
                saved = getSavedAppIcons()[packageName],
                now = now,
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
