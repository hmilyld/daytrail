package com.hmilyld.daytrail.data.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 把生成的壁纸写进系统相册。
 *
 * minSdk 31，写入自己创建的图片不需要存储权限。仍然用「先占位、写完再落定」：
 * 中途被取消或压缩失败时删掉占位行，否则相册里会留一张打不开的空图。
 *
 * 失败必须带原因回去——静默失败会让用户以为已经保存过了。
 */
object WallpaperWriter {
    suspend fun save(
        context: Context,
        bitmap: Bitmap,
        folder: String,
        displayName: String,
    ): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val values =
                    ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/$folder",
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                val uri =
                    resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("相册不可写")

                try {
                    resolver.openOutputStream(uri)?.use { stream ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                            error("图片编码失败")
                        }
                    } ?: error("相册不可写")

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } catch (failure: Exception) {
                    resolver.delete(uri, null, null)
                    throw failure
                }
            }
        }
}
