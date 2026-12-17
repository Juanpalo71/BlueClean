package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.MediaAccessLevel

object MediaPermissionHelper {

    fun requiredMediaPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.P -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
        )
    }

    fun checkMediaAccessLevel(context: Context): MediaAccessLevel {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val hasImages = isGranted(context, Manifest.permission.READ_MEDIA_IMAGES)
                val hasVideo = isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
                val hasPartial = isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                when {
                    hasImages && hasVideo -> MediaAccessLevel.FULL
                    hasImages || hasVideo || hasPartial -> MediaAccessLevel.PARTIAL
                    else -> MediaAccessLevel.NONE
                }
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU -> {
                val hasImages = isGranted(context, Manifest.permission.READ_MEDIA_IMAGES)
                val hasVideo = isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
                when {
                    hasImages && hasVideo -> MediaAccessLevel.FULL
                    hasImages || hasVideo -> MediaAccessLevel.PARTIAL
                    else -> MediaAccessLevel.NONE
                }
            }
            else -> {
                val hasRead = isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
                val hasWrite = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                    isGranted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    true
                }
                if (hasRead && hasWrite) MediaAccessLevel.FULL else MediaAccessLevel.NONE
            }
        }
    }

    private fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}
